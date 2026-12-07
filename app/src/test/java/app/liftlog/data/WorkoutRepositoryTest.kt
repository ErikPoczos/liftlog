package app.liftlog.data

import app.liftlog.data.db.AppDatabase
import app.liftlog.data.repository.DoneResult
import app.liftlog.data.repository.ExerciseRepository
import app.liftlog.data.repository.ExerciseSaveResult
import app.liftlog.data.repository.FinishResult
import app.liftlog.data.repository.StartResult
import app.liftlog.data.repository.WorkoutRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
class WorkoutRepositoryTest {
    private lateinit var db: AppDatabase
    private lateinit var clock: MutableClock
    private lateinit var repo: WorkoutRepository
    private lateinit var exercises: ExerciseRepository

    @Before
    fun setUp() {
        db = testDatabase()
        clock = MutableClock()
        repo = WorkoutRepository(db, clock)
        exercises = ExerciseRepository(db)
    }

    @After
    fun tearDown() = db.close()

    private suspend fun bench() = exercises.observeExercisesWithBest().first().first { it.name == AppDatabase.SEED_EXERCISE }.id

    private suspend fun start(): Long = (repo.startWorkout() as StartResult.Started).workoutId

    @Test
    fun start_storesStartTime_andOnlyOneActive() = runTest {
        val id = start()
        val active = repo.observeActiveWorkout().first()
        assertEquals(id, active?.workout?.id)
        assertEquals(clock.now, active?.workout?.startTime)
        assertNull(active?.workout?.endTime)
        assertEquals(StartResult.AlreadyActive, repo.startWorkout())
    }

    @Test
    fun addExercise_appendsWithOneEmptySet_duplicatesAllowed() = runTest {
        val id = start()
        repo.addExercise(id, bench())
        repo.addExercise(id, bench())
        val detail = repo.observeActiveWorkout().first()!!
        assertEquals(listOf(0, 1), detail.exercises.map { it.workoutExercise.position })
        detail.exercises.forEach {
            assertEquals(1, it.sets.size)
            assertNull(it.sets.single().weightKg)
            assertFalse(it.sets.single().isDone)
        }
    }

    @Test
    fun removeExercise_renumbersAndCascadesSets() = runTest {
        val id = start()
        val first = repo.addExercise(id, bench())
        repo.addExercise(id, bench())
        repo.removeWorkoutExercise(first)
        val detail = repo.observeActiveWorkout().first()!!
        assertEquals(listOf(0), detail.exercises.map { it.workoutExercise.position })
        assertTrue(db.workoutSetDao().getForWorkoutExercise(first).isEmpty())
    }

    @Test
    fun deleteSet_renumbersRemaining() = runTest {
        val id = start()
        val we = repo.addExercise(id, bench())
        repo.addSet(we)
        repo.addSet(we)
        val sets = db.workoutSetDao().getForWorkoutExercise(we)
        repo.deleteSet(sets[1].id)
        val left = db.workoutSetDao().getForWorkoutExercise(we)
        assertEquals(listOf(sets[0].id, sets[2].id), left.map { it.id })
        assertEquals(listOf(0, 1), left.map { it.position })
    }

    @Test
    fun setDone_requiresBothValues_andClearingUnticks() = runTest {
        val id = start()
        val we = repo.addExercise(id, bench())
        val set = db.workoutSetDao().getForWorkoutExercise(we).single().id
        assertEquals(DoneResult.MissingValues, repo.setDone(set, true))
        repo.updateSet(set, 80.0, null)
        assertEquals(DoneResult.MissingValues, repo.setDone(set, true))
        repo.updateSet(set, 80.0, 8)
        assertEquals(DoneResult.Ok, repo.setDone(set, true))
        assertTrue(db.workoutSetDao().getById(set)!!.isDone)
        repo.updateSet(set, 80.0, null)
        assertFalse(db.workoutSetDao().getById(set)!!.isDone)
    }

    @Test
    fun finish_withoutDoneSets_isRefused() = runTest {
        val id = start()
        repo.addExercise(id, bench())
        assertEquals(FinishResult.NoDoneSets, repo.finishWorkout(id))
        assertNotNull(repo.observeActiveWorkout().first())
    }

    @Test
    fun finish_removesUntickedSetsAndEmptyExercises_andStoresEndTime() = runTest {
        val squat = (exercises.createExercise("Squat") as ExerciseSaveResult.Saved).id
        val id = start()
        val empty = repo.addExercise(id, squat)
        val we = repo.addExercise(id, bench())
        repo.addSet(we)
        val sets = db.workoutSetDao().getForWorkoutExercise(we)
        repo.updateSet(sets[1].id, 80.0, 8)
        repo.setDone(sets[1].id, true)
        assertEquals(2, repo.countUntickedSets(id))

        clock.now = clock.now.plus(Duration.ofMinutes(65))
        assertEquals(FinishResult.Finished, repo.finishWorkout(id))

        assertNull(repo.observeActiveWorkout().first())
        val detail = repo.observeWorkout(id).first()!!
        assertEquals(clock.now, detail.workout.endTime)
        assertEquals(listOf(we), detail.exercises.map { it.workoutExercise.id })
        assertEquals(0, detail.exercises.single().workoutExercise.position)
        assertEquals(listOf(sets[1].id), detail.exercises.single().sets.map { it.id })
        assertNull(db.workoutExerciseDao().getById(empty))
        assertEquals(1, repo.observeFinishedWorkouts().first().single().exerciseCount)
    }

    @Test
    fun rename_trims_andBlankClearsCustomName() = runTest {
        val id = start()
        repo.renameWorkout(id, "  Push day ")
        assertEquals("Push day", repo.observeWorkout(id).first()?.workout?.customName)
        repo.renameWorkout(id, "  ")
        assertNull(repo.observeWorkout(id).first()?.workout?.customName)
    }

    @Test
    fun deleteWorkout_cascadesToExercisesAndSets() = runTest {
        val id = start()
        val we = repo.addExercise(id, bench())
        repo.deleteWorkout(id)
        assertNull(repo.observeWorkout(id).first())
        assertNull(db.workoutExerciseDao().getById(we))
        assertTrue(db.workoutSetDao().getForWorkoutExercise(we).isEmpty())
        assertTrue(repo.startWorkout() is StartResult.Started)
    }
}
