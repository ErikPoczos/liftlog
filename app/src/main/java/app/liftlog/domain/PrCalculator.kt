package app.liftlog.domain

import java.time.Instant

/** A done set with a weight, plus everything needed to put it in chronological order. */
data class PrCandidate(
    val setId: Long,
    val exerciseId: Long,
    val workoutId: Long,
    val workoutStart: Instant,
    val isActiveWorkout: Boolean,
    val exercisePosition: Int,
    val setPosition: Int,
    val weightKg: Double,
)

/** Personal records (SPEC 5.1). Computed from stored sets, never stored. */
object PrCalculator {

    /**
     * Chronological order: finished workouts by start time (then id), the active workout last;
     * inside a workout by exercise position, then set position.
     */
    private val chronological = compareBy<PrCandidate>(
        { it.isActiveWorkout },
        { it.workoutStart },
        { it.workoutId },
        { it.exercisePosition },
        { it.setPosition },
    )

    /**
     * IDs of the sets that are PRs: weight strictly greater than every earlier done set of the same
     * exercise. The first set of an exercise only sets the bar and is not a PR; ties are not PRs.
     * Each set is compared only with earlier ones, so a past set keeps the badge it earned when it
     * was logged (SPEC 4.2).
     */
    fun prSetIds(candidates: List<PrCandidate>): Set<Long> {
        val result = mutableSetOf<Long>()
        candidates.groupBy { it.exerciseId }.values.forEach { sets ->
            var best: Double? = null
            sets.sortedWith(chronological).forEach { set ->
                val current = best
                if (current != null && set.weightKg > current) result += set.setId
                if (current == null || set.weightKg > current) best = set.weightKg
            }
        }
        return result
    }
}
