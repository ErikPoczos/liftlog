package app.liftlog.data.repository

import androidx.room.withTransaction
import app.liftlog.data.db.AppDatabase
import app.liftlog.data.db.HistorySetRow
import app.liftlog.data.db.PrSetDetailRow
import app.liftlog.data.db.PrSetRow
import app.liftlog.data.db.RecentWorkoutExerciseRow
import app.liftlog.data.db.Workout
import app.liftlog.data.db.WorkoutDetail
import app.liftlog.data.db.WorkoutExercise
import app.liftlog.data.db.WorkoutListItem
import app.liftlog.data.db.WorkoutSet
import app.liftlog.domain.PastSet
import app.liftlog.domain.PrCalculator
import app.liftlog.domain.PrCandidate
import app.liftlog.domain.PreviousSet
import app.liftlog.domain.PreviousValues
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

sealed interface StartResult {
    data class Started(val workoutId: Long) : StartResult
    data object AlreadyActive : StartResult
}

sealed interface FinishResult {
    data object Finished : FinishResult
    data object NoDoneSets : FinishResult
}

sealed interface DoneResult {
    data object Ok : DoneResult
    data object MissingValues : DoneResult
}

/** A PR set from a finished workout, for the home summary. */
data class RecentPr(
    val setId: Long,
    val workoutId: Long,
    val exerciseName: String,
    val weightKg: Double,
    val reps: Int,
    val workoutStart: Instant,
)

/** A finished workout with the names of its exercises in order, for the home summary. */
data class RecentWorkout(
    val id: Long,
    val customName: String?,
    val startTime: Instant,
    val endTime: Instant,
    val exerciseNames: List<String>,
)

/** Workout operations from DESIGN.md §5. Room is the single source of truth. */
@Singleton
class WorkoutRepository @Inject constructor(
    private val db: AppDatabase,
    private val clock: Clock,
) {
    private val workoutDao = db.workoutDao()
    private val exerciseDao = db.workoutExerciseDao()
    private val setDao = db.workoutSetDao()

    fun observeActiveWorkout(): Flow<WorkoutDetail?> = workoutDao.observeActiveDetail().map { it?.sorted() }

    fun observeWorkout(id: Long): Flow<WorkoutDetail?> = workoutDao.observeDetail(id).map { it?.sorted() }

    fun observeFinishedWorkouts(): Flow<List<WorkoutListItem>> = workoutDao.observeFinished()

    /** IDs of the sets that are PRs among all sets of these exercises (SPEC 5.1, 4.2). */
    fun observePrSetIds(exerciseIds: Collection<Long>): Flow<Set<Long>> =
        if (exerciseIds.isEmpty()) {
            flowOf(emptySet())
        } else {
            workoutDao.observePrSets(exerciseIds.distinct()).map { rows ->
                PrCalculator.prSetIds(rows.map { it.toCandidate() })
            }
        }

    private fun PrSetRow.toCandidate() = PrCandidate(
        setId, exerciseId, workoutId, workoutStart, isActiveWorkout, exercisePosition, setPosition, weightKg,
    )

    /** Last time's sets per exercise, from the most recent finished workout containing it (SPEC 3.6). */
    fun observePreviousSets(exerciseIds: Collection<Long>): Flow<Map<Long, List<PreviousSet>>> =
        if (exerciseIds.isEmpty()) {
            flowOf(emptyMap())
        } else {
            workoutDao.observeFinishedSets(exerciseIds.distinct()).map { rows ->
                PreviousValues.byExercise(rows.map { it.toPastSet() })
            }
        }

    private fun HistorySetRow.toPastSet() =
        PastSet(exerciseId, workoutId, exercisePosition, setPosition, weightKg, reps)

    /**
     * PR sets from finished workouts started at or after [since], newest workout first, then by
     * exercise position. PRs are computed by [PrCalculator] against the full history, not only the
     * window. When one exercise has several PR sets in the same workout, only the heaviest is kept.
     */
    fun observeRecentPrs(since: Instant): Flow<List<RecentPr>> =
        workoutDao.observeAllPrSets().map { rows ->
            val prIds = PrCalculator.prSetIds(
                rows.map {
                    PrCandidate(
                        it.setId, it.exerciseId, it.workoutId, it.workoutStart, it.isActiveWorkout,
                        it.exercisePosition, it.setPosition, it.weightKg,
                    )
                },
            )
            rows.asSequence()
                .filter { it.setId in prIds && !it.isActiveWorkout && it.workoutStart >= since && it.reps != null }
                .groupBy { it.workoutId to it.exerciseId }
                .values
                .map { sets -> sets.maxBy { it.weightKg } }
                .sortedWith(
                    compareByDescending<PrSetDetailRow> { it.workoutStart }
                        .thenByDescending { it.workoutId }
                        .thenBy { it.exercisePosition }
                        .thenBy { it.setPosition },
                )
                .map { RecentPr(it.setId, it.workoutId, it.exerciseName, it.weightKg, it.reps!!, it.workoutStart) }
        }

    /** The [limit] most recent finished workouts with their exercise names in order, newest first. */
    fun observeRecentWorkouts(limit: Int): Flow<List<RecentWorkout>> =
        workoutDao.observeRecentFinishedExercises(limit).map { rows ->
            rows.groupBy { it.workoutId }.values.map { group: List<RecentWorkoutExerciseRow> ->
                val first = group.first()
                RecentWorkout(
                    id = first.workoutId,
                    customName = first.customName,
                    startTime = first.startTime,
                    endTime = first.endTime,
                    exerciseNames = group.mapNotNull { it.exerciseName },
                )
            }
        }

    suspend fun startWorkout(): StartResult = db.withTransaction {
        if (workoutDao.getActive() != null) {
            StartResult.AlreadyActive
        } else {
            StartResult.Started(workoutDao.insert(Workout(startTime = clock.instant())))
        }
    }

    /** Deletes a workout with all its exercises and sets (discard an active one, delete a finished one). */
    suspend fun deleteWorkout(workoutId: Long) = workoutDao.deleteById(workoutId)

    /** Blank name clears the custom name, so the automatic name is shown again (SPEC 3.5). */
    suspend fun renameWorkout(workoutId: Long, rawName: String) =
        workoutDao.setCustomName(workoutId, rawName.trim().ifEmpty { null })

    /** Appends the exercise with one empty set (SPEC 3.2). */
    suspend fun addExercise(workoutId: Long, exerciseId: Long): Long = db.withTransaction {
        val position = (exerciseDao.maxPosition(workoutId) ?: -1) + 1
        val id = exerciseDao.insert(WorkoutExercise(workoutId = workoutId, exerciseId = exerciseId, position = position))
        setDao.insert(WorkoutSet(workoutExerciseId = id, position = 0))
        id
    }

    /** Used by the exercise picker; does nothing when no workout is active. */
    suspend fun addExerciseToActiveWorkout(exerciseId: Long): Long? = db.withTransaction {
        workoutDao.getActive()?.let { addExercise(it.id, exerciseId) }
    }

    suspend fun removeWorkoutExercise(workoutExerciseId: Long) = db.withTransaction {
        val entry = exerciseDao.getById(workoutExerciseId) ?: return@withTransaction
        exerciseDao.deleteById(workoutExerciseId)
        renumberExercises(entry.workoutId)
    }

    suspend fun addSet(workoutExerciseId: Long): Long = db.withTransaction {
        val position = (setDao.maxPosition(workoutExerciseId) ?: -1) + 1
        setDao.insert(WorkoutSet(workoutExerciseId = workoutExerciseId, position = position))
    }

    suspend fun deleteSet(setId: Long) = db.withTransaction {
        val set = setDao.getById(setId) ?: return@withTransaction
        setDao.deleteById(setId)
        setDao.getForWorkoutExercise(set.workoutExerciseId).forEachIndexed { index, s ->
            if (s.position != index) setDao.setPosition(s.id, index)
        }
    }

    /** Stores both values; a done set whose weight or reps becomes empty is unticked (SPEC 3.3). */
    suspend fun updateSet(setId: Long, weightKg: Double?, reps: Int?) = db.withTransaction {
        val set = setDao.getById(setId) ?: return@withTransaction
        setDao.update(
            set.copy(weightKg = weightKg, reps = reps, isDone = set.isDone && weightKg != null && reps != null),
        )
    }

    suspend fun setDone(setId: Long, done: Boolean): DoneResult = db.withTransaction {
        val set = setDao.getById(setId) ?: return@withTransaction DoneResult.Ok
        if (done && (set.weightKg == null || set.reps == null)) {
            DoneResult.MissingValues
        } else {
            setDao.update(set.copy(isDone = done))
            DoneResult.Ok
        }
    }

    suspend fun countUntickedSets(workoutId: Long): Int = setDao.count(workoutId, done = false)

    suspend fun countDoneSets(workoutId: Long): Int = setDao.count(workoutId, done = true)

    /** Removes unticked sets and exercises left empty, then stores the end time (SPEC 3.5). */
    suspend fun finishWorkout(workoutId: Long): FinishResult = db.withTransaction {
        if (setDao.count(workoutId, done = true) == 0) {
            FinishResult.NoDoneSets
        } else {
            setDao.deleteUnticked(workoutId)
            exerciseDao.deleteEmpty(workoutId)
            renumberExercises(workoutId)
            workoutDao.setEndTime(workoutId, clock.instant())
            FinishResult.Finished
        }
    }

    private suspend fun renumberExercises(workoutId: Long) {
        exerciseDao.getForWorkout(workoutId).forEachIndexed { index, entry ->
            if (entry.position != index) exerciseDao.setPosition(entry.id, index)
        }
    }
}
