package app.liftlog.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class PreviousValuesTest {
    private val bench = 1L
    private val squat = 2L

    private fun set(exercise: Long, workout: Long, exercisePos: Int, setPos: Int, kg: Double, reps: Int) =
        PastSet(exercise, workout, exercisePos, setPos, kg, reps)

    @Test
    fun noHistory_givesNothing() {
        assertEquals(emptyMap<Long, List<PreviousSet>>(), PreviousValues.byExercise(emptyList()))
    }

    @Test
    fun usesOnlyTheMostRecentWorkoutPerExercise_inSetOrder() {
        // Workout 20 is newer than workout 10. Squat was not in workout 20.
        val rows = listOf(
            set(bench, 20, 0, 1, 82.5, 6),
            set(bench, 20, 0, 0, 80.0, 8),
            set(bench, 10, 0, 0, 70.0, 10),
            set(bench, 10, 0, 1, 70.0, 10),
            set(bench, 10, 0, 2, 70.0, 10),
            set(squat, 10, 1, 0, 100.0, 5),
        )
        val result = PreviousValues.byExercise(rows)
        assertEquals(listOf(PreviousSet(80.0, 8), PreviousSet(82.5, 6)), result[bench])
        assertEquals(listOf(PreviousSet(100.0, 5)), result[squat])
    }

    @Test
    fun exerciseTwiceInAWorkout_usesTheFirstEntry() {
        val rows = listOf(
            set(bench, 20, 0, 0, 60.0, 12),
            set(bench, 20, 2, 0, 40.0, 20),
            set(bench, 20, 2, 1, 40.0, 20),
        )
        assertEquals(listOf(PreviousSet(60.0, 12)), PreviousValues.byExercise(rows)[bench])
    }
}
