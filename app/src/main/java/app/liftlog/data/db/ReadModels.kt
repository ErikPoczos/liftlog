package app.liftlog.data.db

import androidx.room.Embedded
import androidx.room.Relation
import java.time.Instant

data class WorkoutExerciseWithSets(
    @Embedded val workoutExercise: WorkoutExercise,
    @Relation(parentColumn = "exerciseId", entityColumn = "id")
    val exercise: Exercise,
    @Relation(parentColumn = "id", entityColumn = "workoutExerciseId")
    val sets: List<WorkoutSet>,
)

/** A workout with its exercises and sets. Children are not ordered; use [sorted]. */
data class WorkoutDetail(
    @Embedded val workout: Workout,
    @Relation(entity = WorkoutExercise::class, parentColumn = "id", entityColumn = "workoutId")
    val exercises: List<WorkoutExerciseWithSets>,
) {
    fun sorted(): WorkoutDetail = copy(
        exercises = exercises
            .sortedBy { it.workoutExercise.position }
            .map { it.copy(sets = it.sets.sortedBy { set -> set.position }) },
    )
}

data class WorkoutListItem(
    val id: Long,
    val customName: String?,
    val startTime: Instant,
    val endTime: Instant?,
    val exerciseCount: Int,
)

data class ExerciseWithBest(
    val id: Long,
    val name: String,
    val bestWeightKg: Double?,
)

/** A done set with weight, with everything needed to order it chronologically (DESIGN.md §4). */
data class PrSetRow(
    val setId: Long,
    val exerciseId: Long,
    val workoutId: Long,
    val workoutStart: Instant,
    val isActiveWorkout: Boolean,
    val exercisePosition: Int,
    val setPosition: Int,
    val weightKg: Double,
)

/** A done set with weight of any exercise, for PRs on the home summary. */
data class PrSetDetailRow(
    val setId: Long,
    val exerciseId: Long,
    val exerciseName: String,
    val workoutId: Long,
    val workoutStart: Instant,
    val workoutEnd: Instant?,
    val isActiveWorkout: Boolean,
    val exercisePosition: Int,
    val setPosition: Int,
    val weightKg: Double,
    val reps: Int?,
)

/** One exercise of a recent finished workout (null name when the workout has no exercises). */
data class RecentWorkoutExerciseRow(
    val workoutId: Long,
    val customName: String?,
    val startTime: Instant,
    val endTime: Instant,
    val exerciseName: String?,
)

/** A done set from a finished workout, newest workout first (SPEC 3.6). */
data class HistorySetRow(
    val exerciseId: Long,
    val workoutId: Long,
    val exercisePosition: Int,
    val setPosition: Int,
    val weightKg: Double,
    val reps: Int,
)
