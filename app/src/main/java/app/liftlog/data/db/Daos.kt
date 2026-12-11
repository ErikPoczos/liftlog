package app.liftlog.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import java.time.Instant

@Dao
interface ExerciseDao {
    @Query(
        """
        SELECT e.id, e.name,
            (SELECT MAX(s.weightKg) FROM workout_set s
                JOIN workout_exercise we ON s.workoutExerciseId = we.id
                JOIN workout w ON we.workoutId = w.id
                WHERE we.exerciseId = e.id AND s.isDone = 1 AND w.endTime IS NOT NULL) AS bestWeightKg
        FROM exercise e
        ORDER BY e.name COLLATE NOCASE, e.id
        """,
    )
    fun observeWithBest(): Flow<List<ExerciseWithBest>>

    @Query("SELECT * FROM exercise WHERE id = :id")
    suspend fun getById(id: Long): Exercise?

    /** Case-insensitive because the column is declared `COLLATE NOCASE`. */
    @Query("SELECT * FROM exercise WHERE name = :name LIMIT 1")
    suspend fun findByName(name: String): Exercise?

    @Insert
    suspend fun insert(exercise: Exercise): Long

    @Update
    suspend fun update(exercise: Exercise)

    @Query("DELETE FROM exercise WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT COUNT(DISTINCT workoutId) FROM workout_exercise WHERE exerciseId = :exerciseId")
    suspend fun countWorkoutsUsing(exerciseId: Long): Int
}

@Dao
interface WorkoutDao {
    @Transaction
    @Query("SELECT * FROM workout WHERE endTime IS NULL ORDER BY id LIMIT 1")
    fun observeActiveDetail(): Flow<WorkoutDetail?>

    @Transaction
    @Query("SELECT * FROM workout WHERE id = :id")
    fun observeDetail(id: Long): Flow<WorkoutDetail?>

    @Query("SELECT * FROM workout WHERE endTime IS NULL ORDER BY id LIMIT 1")
    suspend fun getActive(): Workout?

    @Query("SELECT * FROM workout WHERE id = :id")
    suspend fun getById(id: Long): Workout?

    @Query(
        """
        SELECT w.id, w.customName, w.startTime, w.endTime,
            (SELECT COUNT(*) FROM workout_exercise we WHERE we.workoutId = w.id) AS exerciseCount
        FROM workout w
        WHERE w.endTime IS NOT NULL
        ORDER BY w.startTime DESC, w.id DESC
        """,
    )
    fun observeFinished(): Flow<List<WorkoutListItem>>

    @Insert
    suspend fun insert(workout: Workout): Long

    @Query("UPDATE workout SET customName = :name WHERE id = :id")
    suspend fun setCustomName(id: Long, name: String?)

    @Query("UPDATE workout SET endTime = :endTime WHERE id = :id")
    suspend fun setEndTime(id: Long, endTime: Instant)

    @Query("DELETE FROM workout WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query(
        """
        SELECT s.id AS setId, we.exerciseId, w.id AS workoutId, w.startTime AS workoutStart,
            (w.endTime IS NULL) AS isActiveWorkout, we.position AS exercisePosition,
            s.position AS setPosition, s.weightKg
        FROM workout_set s
        JOIN workout_exercise we ON s.workoutExerciseId = we.id
        JOIN workout w ON we.workoutId = w.id
        WHERE s.isDone = 1 AND s.weightKg IS NOT NULL AND we.exerciseId IN (:exerciseIds)
        ORDER BY isActiveWorkout ASC, w.startTime ASC, w.id ASC, we.position ASC, s.position ASC
        """,
    )
    fun observePrSets(exerciseIds: List<Long>): Flow<List<PrSetRow>>

    @Query(
        """
        SELECT we.exerciseId, w.id AS workoutId, we.position AS exercisePosition,
            s.position AS setPosition, s.weightKg, s.reps
        FROM workout_set s
        JOIN workout_exercise we ON s.workoutExerciseId = we.id
        JOIN workout w ON we.workoutId = w.id
        WHERE w.endTime IS NOT NULL AND s.isDone = 1 AND s.weightKg IS NOT NULL AND s.reps IS NOT NULL
            AND we.exerciseId IN (:exerciseIds)
        ORDER BY w.startTime DESC, w.id DESC, we.position ASC, s.position ASC
        """,
    )
    fun observeFinishedSets(exerciseIds: List<Long>): Flow<List<HistorySetRow>>

    /** Like [observePrSets], for every exercise, with name, reps and workout end (home "Recent PRs"). */
    @Query(
        """
        SELECT s.id AS setId, we.exerciseId, e.name AS exerciseName, w.id AS workoutId,
            w.startTime AS workoutStart, w.endTime AS workoutEnd, (w.endTime IS NULL) AS isActiveWorkout,
            we.position AS exercisePosition, s.position AS setPosition, s.weightKg, s.reps
        FROM workout_set s
        JOIN workout_exercise we ON s.workoutExerciseId = we.id
        JOIN workout w ON we.workoutId = w.id
        JOIN exercise e ON we.exerciseId = e.id
        WHERE s.isDone = 1 AND s.weightKg IS NOT NULL
        ORDER BY isActiveWorkout ASC, w.startTime ASC, w.id ASC, we.position ASC, s.position ASC
        """,
    )
    fun observeAllPrSets(): Flow<List<PrSetDetailRow>>

    /**
     * Exercise names of the [limit] most recent finished workouts, one row per workout exercise
     * (a workout without exercises gives one row with a null name), newest workout first.
     */
    @Query(
        """
        SELECT w.id AS workoutId, w.customName, w.startTime, w.endTime, e.name AS exerciseName
        FROM (SELECT * FROM workout WHERE endTime IS NOT NULL ORDER BY startTime DESC, id DESC LIMIT :limit) w
        LEFT JOIN workout_exercise we ON we.workoutId = w.id
        LEFT JOIN exercise e ON we.exerciseId = e.id
        ORDER BY w.startTime DESC, w.id DESC, we.position ASC
        """,
    )
    fun observeRecentFinishedExercises(limit: Int): Flow<List<RecentWorkoutExerciseRow>>
}

@Dao
interface WorkoutExerciseDao {
    @Insert
    suspend fun insert(workoutExercise: WorkoutExercise): Long

    @Query("SELECT * FROM workout_exercise WHERE id = :id")
    suspend fun getById(id: Long): WorkoutExercise?

    @Query("SELECT * FROM workout_exercise WHERE workoutId = :workoutId ORDER BY position")
    suspend fun getForWorkout(workoutId: Long): List<WorkoutExercise>

    @Query("SELECT MAX(position) FROM workout_exercise WHERE workoutId = :workoutId")
    suspend fun maxPosition(workoutId: Long): Int?

    @Query("UPDATE workout_exercise SET position = :position WHERE id = :id")
    suspend fun setPosition(id: Long, position: Int)

    @Query("DELETE FROM workout_exercise WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query(
        """
        DELETE FROM workout_exercise
        WHERE workoutId = :workoutId AND id NOT IN (SELECT workoutExerciseId FROM workout_set)
        """,
    )
    suspend fun deleteEmpty(workoutId: Long)
}

@Dao
interface WorkoutSetDao {
    @Insert
    suspend fun insert(set: WorkoutSet): Long

    @Query("SELECT * FROM workout_set WHERE id = :id")
    suspend fun getById(id: Long): WorkoutSet?

    @Query("SELECT * FROM workout_set WHERE workoutExerciseId = :workoutExerciseId ORDER BY position")
    suspend fun getForWorkoutExercise(workoutExerciseId: Long): List<WorkoutSet>

    @Query("SELECT MAX(position) FROM workout_set WHERE workoutExerciseId = :workoutExerciseId")
    suspend fun maxPosition(workoutExerciseId: Long): Int?

    @Update
    suspend fun update(set: WorkoutSet)

    @Query("UPDATE workout_set SET position = :position WHERE id = :id")
    suspend fun setPosition(id: Long, position: Int)

    @Query("DELETE FROM workout_set WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query(
        """
        SELECT COUNT(*) FROM workout_set
        WHERE isDone = :done AND workoutExerciseId IN (SELECT id FROM workout_exercise WHERE workoutId = :workoutId)
        """,
    )
    suspend fun count(workoutId: Long, done: Boolean): Int

    @Query(
        """
        DELETE FROM workout_set
        WHERE isDone = 0 AND workoutExerciseId IN (SELECT id FROM workout_exercise WHERE workoutId = :workoutId)
        """,
    )
    suspend fun deleteUnticked(workoutId: Long)
}
