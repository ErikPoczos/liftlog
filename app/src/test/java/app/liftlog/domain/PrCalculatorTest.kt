package app.liftlog.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class PrCalculatorTest {
    private val bench = 1L
    private val squat = 2L
    private var nextId = 1L

    private fun set(
        kg: Double,
        workout: Long,
        exercise: Long = bench,
        exercisePos: Int = 0,
        setPos: Int = 0,
        active: Boolean = false,
    ) = PrCandidate(
        setId = nextId++,
        exerciseId = exercise,
        workoutId = workout,
        workoutStart = Instant.parse("2026-12-01T08:00:00Z").plusSeconds(workout * 86_400),
        isActiveWorkout = active,
        exercisePosition = exercisePos,
        setPosition = setPos,
        weightKg = kg,
    )

    private fun prs(vararg sets: PrCandidate) = PrCalculator.prSetIds(sets.toList())

    @Test
    fun firstSetEver_isNotAPr() {
        assertEquals(emptySet<Long>(), prs(set(100.0, workout = 1)))
    }

    @Test
    fun specExample_tieIsNotAPr_strictIncreaseIs() {
        val earlier = set(80.0, workout = 1)
        val tie = set(80.0, workout = 2, setPos = 0)
        val heavier = set(82.5, workout = 2, setPos = 1)
        val equalAgain = set(82.5, workout = 2, setPos = 2)
        assertEquals(setOf(heavier.setId), prs(earlier, tie, heavier, equalAgain))
    }

    @Test
    fun orderInsideAWorkout_exercisePositionThenSetPosition() {
        // Bench appears twice in workout 1; the second entry comes later.
        val a = set(60.0, workout = 1, exercisePos = 0, setPos = 0)
        val b = set(70.0, workout = 1, exercisePos = 2, setPos = 0)
        val c = set(65.0, workout = 1, exercisePos = 0, setPos = 1)
        assertEquals(setOf(c.setId, b.setId), prs(b, c, a))
    }

    @Test
    fun activeWorkout_comesLast_evenIfStartedEarlier() {
        val active = set(90.0, workout = 0, active = true)
        val finished = set(85.0, workout = 5)
        assertEquals(setOf(active.setId), prs(active, finished))
    }

    @Test
    fun finishedWorkoutsOrderedByStartTime() {
        val newer = set(100.0, workout = 3)
        val older = set(90.0, workout = 1)
        assertEquals(setOf(newer.setId), prs(newer, older))
    }

    @Test
    fun exercisesAreIndependent() {
        val benchFirst = set(100.0, workout = 1)
        val squatFirst = set(60.0, workout = 1, exercise = squat, exercisePos = 1)
        val squatHeavier = set(80.0, workout = 2, exercise = squat)
        assertEquals(setOf(squatHeavier.setId), prs(benchFirst, squatFirst, squatHeavier))
    }

    @Test
    fun removingAnEarlierSet_changesLaterResults() {
        val old = set(100.0, workout = 1)
        val later = set(95.0, workout = 2)
        val latest = set(97.5, workout = 3)
        assertEquals(emptySet<Long>(), prs(old, later, latest))
        assertEquals(setOf(latest.setId), prs(later, latest))
    }
}
