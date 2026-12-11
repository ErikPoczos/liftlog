package app.liftlog.data.demo

import androidx.room.withTransaction
import app.liftlog.data.db.AppDatabase
import app.liftlog.data.db.Exercise
import app.liftlog.data.db.Workout
import app.liftlog.data.db.WorkoutExercise
import app.liftlog.data.db.WorkoutSet
import app.liftlog.domain.HevyCsv
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import javax.inject.Singleton

/** Reads the bundled demo CSV (Hevy export layout, `assets/demo/hevy_workouts.csv`). */
fun interface DemoCsvSource {
    fun read(): String
}

sealed interface DemoLoadResult {
    /** [workouts] finished workouts were inserted. */
    data class Loaded(val workouts: Int) : DemoLoadResult

    /** Nothing inserted because finished workouts already exist. */
    data object HistoryNotEmpty : DemoLoadResult
}

/** "Load demo data" (SPEC 6.2): fills an empty history with sample workouts. */
@Singleton
class DemoDataRepository @Inject constructor(
    private val db: AppDatabase,
    private val clock: Clock,
    private val source: DemoCsvSource,
) {
    /**
     * Inserts the demo workouts as finished workouts with all sets done, in one transaction.
     * All times move by the same whole number of days so the newest demo workout falls on
     * yesterday (local date of [clock]); each workout keeps its local time of day. Exercises are
     * matched by name ignoring case and created when missing. An active workout is left alone.
     */
    suspend fun loadDemoData(): DemoLoadResult = db.withTransaction {
        if (hasFinishedWorkouts()) return@withTransaction DemoLoadResult.HistoryNotEmpty

        val zone = clock.zone
        val demo = HevyCsv.parse(source.read(), zone)
        val newest = demo.maxOfOrNull { it.start } ?: return@withTransaction DemoLoadResult.Loaded(0)
        val yesterday = LocalDate.now(clock).minusDays(1)
        val days = ChronoUnit.DAYS.between(newest.atZone(zone).toLocalDate(), yesterday)
        fun Instant.shifted(): Instant = atZone(zone).plusDays(days).toInstant()

        val exerciseDao = db.exerciseDao()

        for (workout in demo) {
            val workoutId = db.workoutDao().insert(
                Workout(customName = workout.title, startTime = workout.start.shifted(), endTime = workout.end.shifted()),
            )
            workout.exercises.forEachIndexed { position, exercise ->
                val exerciseId = exerciseDao.findByName(exercise.name)?.id
                    ?: exerciseDao.insert(Exercise(name = exercise.name))
                val entryId = db.workoutExerciseDao().insert(
                    WorkoutExercise(workoutId = workoutId, exerciseId = exerciseId, position = position),
                )
                exercise.sets.forEachIndexed { setPosition, set ->
                    db.workoutSetDao().insert(
                        WorkoutSet(
                            workoutExerciseId = entryId,
                            position = setPosition,
                            weightKg = set.weightKg,
                            reps = set.reps,
                            isDone = true,
                        ),
                    )
                }
            }
        }
        DemoLoadResult.Loaded(demo.size)
    }

    private fun hasFinishedWorkouts(): Boolean =
        db.query("SELECT EXISTS(SELECT 1 FROM workout WHERE endTime IS NOT NULL)", null).use { cursor ->
            cursor.moveToFirst() && cursor.getInt(0) == 1
        }
}
