package app.liftlog.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.liftlog.data.db.AppDatabase
import app.liftlog.data.db.Exercise
import app.liftlog.data.demo.DemoCsvSource
import app.liftlog.data.demo.DemoDataRepository
import app.liftlog.data.demo.DemoLoadResult
import app.liftlog.data.repository.StartResult
import app.liftlog.data.repository.WorkoutRepository
import app.liftlog.di.DemoModule
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant

/** Demo data (SPEC 4.4) loaded from the real bundled CSV. The test clock runs in UTC on 2026-12-14. */
@RunWith(RobolectricTestRunner::class)
class DemoDataRepositoryTest {
    private lateinit var db: AppDatabase
    private lateinit var clock: MutableClock
    private lateinit var repo: DemoDataRepository

    @Before
    fun setUp() {
        db = testDatabase()
        clock = MutableClock()
        val context = ApplicationProvider.getApplicationContext<Context>()
        val source = DemoCsvSource {
            context.assets.open(DemoModule.DEMO_CSV_ASSET).bufferedReader().use { it.readText() }
        }
        repo = DemoDataRepository(db, clock, source)
    }

    @After
    fun tearDown() = db.close()

    private fun count(sql: String): Int = db.query(sql, null).use { it.moveToFirst(); it.getInt(0) }

    @Test
    fun loadsAllWorkouts_newestEndsUpYesterdayAtItsTimeOfDay() = runTest {
        assertEquals(DemoLoadResult.Loaded(23), repo.loadDemoData())

        val finished = db.workoutDao().observeFinished().first()
        assertEquals(23, finished.size)
        // Newest in the CSV: "Upper body", 04 Dec 2026 16:31–17:43, 7 exercises; yesterday is 13 Dec.
        val newest = finished.first()
        assertEquals("Upper body", newest.customName)
        assertEquals(Instant.parse("2026-12-13T16:31:00Z"), newest.startTime)
        assertEquals(Instant.parse("2026-12-13T17:43:00Z"), newest.endTime)
        assertEquals(7, newest.exerciseCount)
        // Oldest: 26 Oct 2026 16:09, moved by the same 9 days.
        val oldest = finished.last()
        assertEquals(Instant.parse("2026-11-04T16:09:00Z"), oldest.startTime)
        assertEquals(Instant.parse("2026-11-04T17:10:00Z"), oldest.endTime)
    }

    @Test
    fun allSetsAreDone_withWeightAndReps() = runTest {
        repo.loadDemoData()
        assertEquals(308, count("SELECT COUNT(*) FROM workout_set"))
        assertEquals(308, count("SELECT COUNT(*) FROM workout_set WHERE isDone = 1 AND weightKg IS NOT NULL AND reps IS NOT NULL"))
    }

    @Test
    fun positionsStartAtZero_inCsvOrder() = runTest {
        repo.loadDemoData()
        val newestId = db.workoutDao().observeFinished().first().first().id
        val entries = db.workoutExerciseDao().getForWorkout(newestId)
        assertEquals((0..6).toList(), entries.map { it.position })
        val first = db.exerciseDao().getById(entries.first().exerciseId)
        assertEquals("Incline Bench Press (Dumbbell)", first?.name)
        val sets = db.workoutSetDao().getForWorkoutExercise(entries.first().id)
        assertEquals(listOf(0, 1), sets.map { it.position })
        assertEquals(listOf(35.0 to 9, 32.5 to 8), sets.map { it.weightKg to it.reps })
    }

    @Test
    fun exercisesAreCreated_andExistingOnesReusedIgnoringCase() = runTest {
        val existing = db.exerciseDao().insert(Exercise(name = "cable crunch"))

        repo.loadDemoData()

        // Seeded "Bench Press" + 18 distinct demo exercises; "Cable Crunch" reuses "cable crunch".
        val exercises = db.exerciseDao().observeWithBest().first()
        assertEquals(19, exercises.size)
        assertEquals("cable crunch", db.exerciseDao().getById(existing)?.name)
        assertEquals(1, exercises.count { it.name.equals("Cable Crunch", ignoreCase = true) })
        assertNotNull(exercises.single { it.id == existing }.bestWeightKg)
    }

    @Test
    fun secondLoad_returnsHistoryNotEmpty() = runTest {
        repo.loadDemoData()
        assertEquals(DemoLoadResult.HistoryNotEmpty, repo.loadDemoData())
        assertEquals(23, db.workoutDao().observeFinished().first().size)
    }

    @Test
    fun existingFinishedWorkout_blocksLoad() = runTest {
        val workouts = WorkoutRepository(db, clock)
        val id = (workouts.startWorkout() as StartResult.Started).workoutId
        db.workoutDao().setEndTime(id, clock.now.plusSeconds(600))

        assertEquals(DemoLoadResult.HistoryNotEmpty, repo.loadDemoData())
        assertEquals(1, count("SELECT COUNT(*) FROM workout"))
    }

    @Test
    fun activeWorkout_isLeftAlone() = runTest {
        val workouts = WorkoutRepository(db, clock)
        val active = (workouts.startWorkout() as StartResult.Started).workoutId

        assertEquals(DemoLoadResult.Loaded(23), repo.loadDemoData())

        assertEquals(active, db.workoutDao().getActive()?.id)
        assertEquals(24, count("SELECT COUNT(*) FROM workout"))
    }
}
