package app.liftlog.domain

/** A done set from a finished workout, in the shape [PreviousValues] needs. */
data class PastSet(
    val exerciseId: Long,
    val workoutId: Long,
    val exercisePosition: Int,
    val setPosition: Int,
    val weightKg: Double,
    val reps: Int,
)

data class PreviousSet(val weightKg: Double, val reps: Int)

/** "Previous" values (SPEC 3.6). */
object PreviousValues {

    /**
     * For each exercise: the sets of the most recent finished workout that contained it, in set order.
     * [newestFirst] must be ordered by workout, newest first (as the repository returns it). If that
     * workout had the exercise more than once, its first entry is used.
     */
    fun byExercise(newestFirst: List<PastSet>): Map<Long, List<PreviousSet>> =
        newestFirst.groupBy { it.exerciseId }.mapValues { (_, sets) ->
            val workoutId = sets.first().workoutId
            val inWorkout = sets.filter { it.workoutId == workoutId }
            val entryPosition = inWorkout.minOf { it.exercisePosition }
            inWorkout
                .filter { it.exercisePosition == entryPosition }
                .sortedBy { it.setPosition }
                .map { PreviousSet(it.weightKg, it.reps) }
        }
}
