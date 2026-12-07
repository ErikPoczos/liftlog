package app.liftlog.data

import android.database.sqlite.SQLiteConstraintException
import app.liftlog.data.db.AppDatabase
import app.liftlog.data.repository.ExerciseDeleteResult
import app.liftlog.data.repository.ExerciseRepository
import app.liftlog.data.repository.ExerciseSaveResult
import app.liftlog.data.repository.StartResult
import app.liftlog.data.repository.WorkoutRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ExerciseRepositoryTest {
    private lateinit var db: AppDatabase
    private lateinit var repo: ExerciseRepository
    private lateinit var workouts: WorkoutRepository

    @Before
    fun setUp() {
        db = testDatabase()
        repo = ExerciseRepository(db)
        workouts = WorkoutRepository(db, MutableClock())
    }

    @After
    fun tearDown() = db.close()

    private suspend fun benchId() = repo.observeExercisesWithBest().first().first { it.name == AppDatabase.SEED_EXERCISE }.id

    @Test
    fun freshDatabase_containsOnlyBenchPress() = runTest {
        val names = repo.observeExercisesWithBest().first().map { it.name }
        assertEquals(listOf(AppDatabase.SEED_EXERCISE), names)
    }

    @Test
    fun list_isAlphabeticalIgnoringCase() = runTest {
        repo.createExercise("squat")
        repo.createExercise("Deadlift")
        val names = repo.observeExercisesWithBest().first().map { it.name }
        assertEquals(listOf("Bench Press", "Deadlift", "squat"), names)
    }

    @Test
    fun create_trimsName() = runTest {
        val id = (repo.createExercise("  Squat  ") as ExerciseSaveResult.Saved).id
        assertEquals("Squat", repo.getExercise(id)?.name)
    }

    @Test
    fun create_blank_isRequired() = runTest {
        assertEquals(ExerciseSaveResult.Required, repo.createExercise("   "))
    }

    @Test
    fun create_duplicateIgnoringCase_isRejected() = runTest {
        assertEquals(ExerciseSaveResult.Duplicate, repo.createExercise(" bench press "))
        assertEquals(1, repo.observeExercisesWithBest().first().size)
    }

    @Test
    fun rename_toOwnNameWithDifferentCase_isAllowed() = runTest {
        val bench = benchId()
        assertEquals(ExerciseSaveResult.Saved(bench), repo.renameExercise(bench, "BENCH PRESS"))
        assertEquals("BENCH PRESS", repo.getExercise(bench)?.name)
    }

    @Test
    fun rename_toOtherExistingName_orBlank_isRejected() = runTest {
        val squat = (repo.createExercise("Squat") as ExerciseSaveResult.Saved).id
        assertEquals(ExerciseSaveResult.Duplicate, repo.renameExercise(squat, "Bench press"))
        assertEquals(ExerciseSaveResult.Required, repo.renameExercise(squat, ""))
        assertEquals("Squat", repo.getExercise(squat)?.name)
    }

    @Test
    fun delete_unused_removesIt() = runTest {
        val squat = (repo.createExercise("Squat") as ExerciseSaveResult.Saved).id
        assertEquals(ExerciseDeleteResult.Deleted, repo.deleteExercise(squat))
        assertNull(repo.getExercise(squat))
    }

    @Test
    fun delete_used_reportsWorkoutCount() = runTest {
        val bench = benchId()
        val workoutId = (workouts.startWorkout() as StartResult.Started).workoutId
        workouts.addExercise(workoutId, bench)
        workouts.addExercise(workoutId, bench)
        assertEquals(ExerciseDeleteResult.InUse(1), repo.deleteExercise(bench))
        assertNotNull(repo.getExercise(bench))
    }

    @Test(expected = SQLiteConstraintException::class)
    fun deletingUsedExerciseDirectly_isRestrictedByForeignKey() = runTest {
        val bench = benchId()
        val workoutId = (workouts.startWorkout() as StartResult.Started).workoutId
        workouts.addExercise(workoutId, bench)
        db.exerciseDao().deleteById(bench)
    }
}
