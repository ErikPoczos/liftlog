package app.liftlog.ui.workout

import app.liftlog.data.MutableClock
import app.liftlog.data.db.AppDatabase
import app.liftlog.data.repository.ExerciseRepository
import app.liftlog.data.repository.ExerciseSaveResult
import app.liftlog.data.repository.StartResult
import app.liftlog.data.repository.WorkoutRepository
import app.liftlog.data.testDatabase
import app.liftlog.domain.IN_PROGRESS_NAME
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
import java.time.Instant

/** Finish flow and naming (SPEC 3.5). The test clock runs in UTC. */
@RunWith(RobolectricTestRunner::class)
class WorkoutFinishViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private lateinit var db: AppDatabase
    private lateinit var clock: MutableClock
    private lateinit var workouts: WorkoutRepository
    private lateinit var vm: WorkoutViewModel
    private var workoutId = 0L
    private var benchEntry = 0L
    private var squatEntry = 0L

    @Before
    fun setUp() {
        db = testDatabase()
        clock = MutableClock(Instant.parse("2026-12-14T17:30:00Z"))
        workouts = WorkoutRepository(db, clock)
        runBlocking {
            val exercises = ExerciseRepository(db)
            val bench = exercises.observeExercisesWithBest().first().single().id
            val squat = (exercises.createExercise("Squat") as ExerciseSaveResult.Saved).id
            workoutId = (workouts.startWorkout() as StartResult.Started).workoutId
            benchEntry = workouts.addExercise(workoutId, bench)
            squatEntry = workouts.addExercise(workoutId, squat)
        }
        vm = WorkoutViewModel(workouts, clock)
        main.keepCollecting(vm.state)
        waitFor("loaded") { vm.state.value.exercises.size == 2 }
    }

    @After
    fun tearDown() = db.close()

    private fun logDoneSet(workoutExerciseId: Long) = runBlocking {
        val set = db.workoutSetDao().getForWorkoutExercise(workoutExerciseId).first()
        workouts.updateSet(set.id, 80.0, 5)
        workouts.setDone(set.id, true)
    }

    @Test
    fun finish_withNoDoneSets_isRefused() {
        vm.onFinishClick()
        waitFor("message") { vm.state.value.dialog == WorkoutDialog.NoDoneSets }
        assertEquals(true, vm.state.value.active)
        vm.onDismissDialog()
        assertEquals(2, vm.state.value.exercises.size)
    }

    @Test
    fun finish_allSetsDone_finishesImmediately_withAutomaticName() {
        logDoneSet(benchEntry)
        logDoneSet(squatEntry)
        clock.now = Instant.parse("2026-12-14T18:30:00Z")
        vm.onFinishClick()
        waitFor("finished") { vm.state.value.loaded && !vm.state.value.active }
        val finished = runBlocking { workouts.observeWorkout(workoutId).first()!! }
        assertEquals(clock.now, finished.workout.endTime)
        assertNull(finished.workout.customName)
        assertEquals(
            "Evening workout",
            app.liftlog.domain.WorkoutNamer.displayName(null, finished.workout.endTime, clock.zone),
        )
    }

    @Test
    fun finish_withUntickedSets_asksFirst_cancelKeepsEverything() {
        logDoneSet(benchEntry)
        vm.onAddSet(benchEntry)
        waitFor("two bench sets") { vm.state.value.exercises[0].sets.size == 2 }

        vm.onFinishClick()
        waitFor("question") { vm.state.value.dialog == WorkoutDialog.Finish(2) }
        assertEquals("Remove 2 unticked sets and finish?", finishQuestion(2))
        vm.onDismissDialog()
        assertEquals(true, vm.state.value.active)
        assertEquals(listOf(2, 1), vm.state.value.exercises.map { it.sets.size })
    }

    @Test
    fun finish_removeAndFinish_dropsUntickedSetsAndEmptyExercises() {
        logDoneSet(benchEntry)
        vm.onFinishClick()
        waitFor("question") { vm.state.value.dialog == WorkoutDialog.Finish(1) }
        vm.onConfirmFinish()
        waitFor("finished") { !vm.state.value.active }
        val finished = runBlocking { workouts.observeWorkout(workoutId).first()!! }
        assertEquals(listOf("Bench Press"), finished.exercises.map { it.exercise.name })
        assertEquals(1, finished.exercises.single().sets.size)
    }

    @Test
    fun finish_flushesAPendingEdit() {
        val setId = vm.state.value.exercises[0].sets.single().setId
        vm.onWeightChange(setId, "70")
        vm.onRepsChange(setId, "10")
        vm.onDoneChange(setId, true)
        waitFor("done") { vm.state.value.exercises[0].sets.single().isDone }
        vm.onFinishClick()
        waitFor("question") { vm.state.value.dialog == WorkoutDialog.Finish(1) }
    }

    @Test
    fun rename_showsCustomName_blankRestoresDefault() {
        assertEquals(IN_PROGRESS_NAME, vm.state.value.displayName)
        vm.onRenameClick()
        assertEquals(WorkoutDialog.Rename, vm.state.value.dialog)
        vm.onRename("  Leg day ")
        waitFor("renamed") { vm.state.value.displayName == "Leg day" }
        assertEquals("Leg day", vm.state.value.customName)
        assertNull(vm.state.value.dialog)

        vm.onRename(" ")
        waitFor("default name") { vm.state.value.displayName == IN_PROGRESS_NAME }
        assertNull(vm.state.value.customName)
    }
}
