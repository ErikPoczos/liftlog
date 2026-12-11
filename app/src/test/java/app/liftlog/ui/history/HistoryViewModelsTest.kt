package app.liftlog.ui.history

import androidx.lifecycle.SavedStateHandle
import app.liftlog.data.MutableClock
import app.liftlog.data.db.AppDatabase
import app.liftlog.data.demo.DemoCsvSource
import app.liftlog.data.demo.DemoDataRepository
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
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Duration
import java.time.Instant

/** History list and detail (SPEC 4.1–4.3). The test clock runs in UTC. */
@RunWith(RobolectricTestRunner::class)
class HistoryViewModelsTest {
    @get:Rule
    val main = MainDispatcherRule()

    private lateinit var db: AppDatabase
    private lateinit var clock: MutableClock
    private lateinit var workouts: WorkoutRepository
    private var bench = 0L
    private val demoCsv = DemoCsvSource {
        listOf(
            "title,start_time,end_time,description,exercise_title,superset_id,exercise_notes,set_index,set_type,weight_kg,reps,distance_km,duration_seconds,rpe",
            "Upper body,\"04 Dec 2026, 16:31\",\"04 Dec 2026, 17:43\",,Bench Press,,,0,normal,80,8,,,",
            "Lower body,\"03 Dec 2026, 07:00\",\"03 Dec 2026, 08:00\",,Squat,,,0,normal,100,5,,,",
        ).joinToString("\n")
    }

    @Before
    fun setUp() {
        db = testDatabase()
        clock = MutableClock()
        workouts = WorkoutRepository(db, clock)
        bench = runBlocking { ExerciseRepository(db).observeExercisesWithBest().first().single().id }
    }

    @After
    fun tearDown() = db.close()

    /** Logs one workout with the given done sets (weight to reps) and finishes it. */
    private fun finishedWorkout(start: String, minutes: Long, vararg sets: Pair<Double, Int>): Long = runBlocking {
        clock.now = Instant.parse(start)
        val id = (workouts.startWorkout() as StartResult.Started).workoutId
        val entry = workouts.addExercise(id, bench)
        sets.forEachIndexed { index, (weight, reps) ->
            val setId = if (index == 0) db.workoutSetDao().getForWorkoutExercise(entry).single().id else workouts.addSet(entry)
            workouts.updateSet(setId, weight, reps)
            workouts.setDone(setId, true)
        }
        clock.now = clock.now.plus(Duration.ofMinutes(minutes))
        workouts.finishWorkout(id)
        id
    }

    private fun history() = HistoryViewModel(workouts, clock, DemoDataRepository(db, clock, demoCsv))

    private fun detail(id: Long) = WorkoutDetailViewModel(SavedStateHandle(mapOf("workoutId" to id)), workouts, clock)

    @Test
    fun emptyHistory() {
        val vm = history()
        main.keepCollecting(vm.state)
        waitFor("loaded") { vm.state.value.loaded }
        assertEquals(emptyList<HistoryItem>(), vm.state.value.items)
    }

    @Test
    fun emptyHistory_loadDemoData_fillsTheList() {
        val vm = history()
        main.keepCollecting(vm.state)
        waitFor("loaded") { vm.state.value.loaded }
        vm.onLoadDemoData()
        waitFor("two demo workouts") { vm.state.value.items.size == 2 && !vm.state.value.loadingDemo }
        // The clock is 2026-12-14, so the newest demo workout moves to yesterday, the other a day earlier.
        val (newest, older) = vm.state.value.items
        assertEquals(HistoryItem(newest.id, "Upper body", "Sun 13 Dec 2026", "1 h 12 min", "1 exercise"), newest)
        assertEquals(HistoryItem(older.id, "Lower body", "Sat 12 Dec 2026", "1 h 00 min", "1 exercise"), older)
    }

    @Test
    fun list_newestFirst_withoutActiveWorkout() {
        finishedWorkout("2026-12-13T07:00:00Z", 45, 80.0 to 8)
        finishedWorkout("2026-12-14T18:00:00Z", 65, 82.5 to 5)
        runBlocking { workouts.startWorkout() }

        val vm = history()
        main.keepCollecting(vm.state)
        waitFor("two items") { vm.state.value.items.size == 2 }
        val (newest, older) = vm.state.value.items
        assertEquals(HistoryItem(newest.id, "Evening workout", "Mon 14 Dec 2026", "1 h 05 min", "1 exercise"), newest)
        assertEquals(HistoryItem(older.id, "Morning workout", "Sun 13 Dec 2026", "45 min", "1 exercise"), older)
    }

    @Test
    fun detail_showsTimesAndSetsInOrder() {
        val id = finishedWorkout("2026-12-14T08:00:00Z", 65, 80.0 to 8, 82.5 to 6)
        val vm = detail(id)
        main.keepCollecting(vm.state)
        waitFor("loaded") { vm.state.value.loaded }
        val state = vm.state.value
        assertEquals("Morning workout", state.displayName)
        assertEquals("Mon 14 Dec 2026", state.date)
        assertEquals("08:00–09:05", state.timeRange)
        assertEquals("1 h 05 min", state.duration)
        assertEquals(listOf("Bench Press"), state.exercises.map { it.name })
        assertEquals(listOf("80 kg × 8", "82.5 kg × 6"), state.exercises.single().sets.map { it.text })
    }

    @Test
    fun detail_rename_andBlankRestoresAutomaticName() {
        val id = finishedWorkout("2026-12-14T13:00:00Z", 30, 60.0 to 10)
        val vm = detail(id)
        main.keepCollecting(vm.state)
        waitFor("loaded") { vm.state.value.displayName == "Afternoon workout" }
        vm.onRenameClick()
        assertEquals(DetailDialog.Rename, vm.state.value.dialog)
        vm.onRename("Bench only")
        waitFor("renamed") { vm.state.value.displayName == "Bench only" }
        vm.onRename("")
        waitFor("automatic again") { vm.state.value.displayName == "Afternoon workout" }
    }

    @Test
    fun detail_delete_afterConfirmation() {
        val id = finishedWorkout("2026-12-14T08:00:00Z", 30, 60.0 to 10)
        val vm = detail(id)
        main.keepCollecting(vm.state)
        waitFor("loaded") { vm.state.value.loaded }

        vm.onDeleteClick()
        assertEquals(DetailDialog.Delete, vm.state.value.dialog)
        vm.onDismissDialog()
        assertEquals(false, vm.state.value.gone)

        vm.onDeleteClick()
        vm.onConfirmDelete()
        waitFor("gone") { vm.state.value.gone }
        assertNull(runBlocking { db.workoutDao().getById(id) })
    }
}
