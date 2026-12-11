package app.liftlog.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

class HevyCsvTest {
    private val header =
        "title,start_time,end_time,description,exercise_title,superset_id,exercise_notes,set_index,set_type,weight_kg,reps,distance_km,duration_seconds,rpe"

    private fun csv(vararg rows: String) = (listOf(header) + rows).joinToString("\n")

    private fun parse(text: String, zone: ZoneId = ZoneOffset.UTC) = HevyCsv.parse(text, zone)

    @Test
    fun quotedFields_embeddedCommasAndEscapedQuotes_emojiTitle() {
        val text = csv(
            "\"\uD83D\uDCAA Push, heavy\",\"04 Dec 2026, 16:31\",\"04 Dec 2026, 17:43\",\"Felt \"\"great\"\", really\"," +
                "\"Bench Press (Barbell)\",\"\",\"notes, with comma\",\"0\",\"normal\",\"80\",\"8\",\"\",\"\",\"\"",
        )
        val workout = parse(text).single()
        assertEquals("\uD83D\uDCAA Push, heavy", workout.title)
        assertEquals(Instant.parse("2026-12-04T16:31:00Z"), workout.start)
        assertEquals(Instant.parse("2026-12-04T17:43:00Z"), workout.end)
        assertEquals(listOf(DemoExercise("Bench Press (Barbell)", listOf(DemoSet(80.0, 8)))), workout.exercises)
    }

    @Test
    fun recordsSplitter_handlesQuotesNewlinesAndCrLf() {
        val records = HevyCsv.records("a,\"b,c\",\"say \"\"hi\"\"\"\r\n\"multi\nline\",,x\r\n")
        assertEquals(listOf(listOf("a", "b,c", "say \"hi\""), listOf("multi\nline", "", "x")), records)
    }

    @Test
    fun emptyWeight_isZero_warmupAndEmptyReps_areSkipped() {
        val text = csv(
            "Legs,\"03 Dec 2026, 15:39\",\"03 Dec 2026, 16:41\",,Squat,,,0,warmup,40,10,,,",
            "Legs,\"03 Dec 2026, 15:39\",\"03 Dec 2026, 16:41\",,Squat,,,1,normal,100,5,,,",
            "Legs,\"03 Dec 2026, 15:39\",\"03 Dec 2026, 16:41\",,Squat,,,2,normal,100,,,,",
            "Legs,\"03 Dec 2026, 15:39\",\"03 Dec 2026, 16:41\",,Pull Up,,,0,normal,,12,,,",
            "Legs,\"03 Dec 2026, 15:39\",\"03 Dec 2026, 16:41\",,Treadmill,,,0,normal,,,2.5,900,",
        )
        val workout = parse(text).single()
        assertEquals(
            listOf(
                DemoExercise("Squat", listOf(DemoSet(100.0, 5))),
                DemoExercise("Pull Up", listOf(DemoSet(0.0, 12))),
            ),
            workout.exercises,
        )
    }

    @Test
    fun grouping_keepsExerciseOrder_andSortsSetsBySetIndex() {
        val text = csv(
            "Upper,\"04 Dec 2026, 16:31\",\"04 Dec 2026, 17:43\",,Row,,,1,normal,60,10,,,",
            "Upper,\"04 Dec 2026, 16:31\",\"04 Dec 2026, 17:43\",,Row,,,0,normal,70,8,,,",
            "Upper,\"04 Dec 2026, 16:31\",\"04 Dec 2026, 17:43\",,Curl,,,0,normal,20,12,,,",
            "Upper,\"04 Dec 2026, 16:31\",\"04 Dec 2026, 17:43\",,Row,,,0,normal,50,15,,,",
            "Upper,\"01 Dec 2026, 09:05\",\"01 Dec 2026, 10:00\",,Press,,,0,normal,40,6,,,",
        )
        val (older, newer) = parse(text)
        assertEquals(Instant.parse("2026-12-01T09:05:00Z"), older.start)
        assertEquals(listOf("Press"), older.exercises.map { it.name })
        assertEquals(listOf("Row", "Curl", "Row"), newer.exercises.map { it.name })
        assertEquals(listOf(DemoSet(70.0, 8), DemoSet(60.0, 10)), newer.exercises.first().sets)
    }

    @Test
    fun sameTitleDifferentStart_areSeparateWorkouts_oldestFirst() {
        val text = csv(
            "Upper body,\"04 Dec 2026, 16:31\",\"04 Dec 2026, 17:43\",,Row,,,0,normal,60,10,,,",
            "Lower body,\"03 Dec 2026, 15:39\",\"03 Dec 2026, 16:41\",,Squat,,,0,normal,100,5,,,",
            "Upper body,\"01 Dec 2026, 16:00\",\"01 Dec 2026, 17:00\",,Row,,,0,normal,55,10,,,",
        )
        val workouts = parse(text)
        assertEquals(listOf("Upper body", "Lower body", "Upper body"), workouts.map { it.title })
        assertTrue(workouts.zipWithNext().all { (a, b) -> a.start < b.start })
    }

    @Test
    fun blankTitle_isNull_andTimesUseTheGivenZone() {
        val zone = ZoneId.of("Europe/Bratislava")
        val text = csv(",\"4 Dec 2026, 16:31\",\"04 Dec 2026, 17:43\",,Row,,,0,normal,60,10,,,")
        val workout = parse("\uFEFF" + text, zone).single()
        assertNull(workout.title)
        assertEquals(Instant.parse("2026-12-04T15:31:00Z"), workout.start)
    }

    @Test
    fun workoutWithoutUsableSets_isDropped() {
        val text = csv("Cardio,\"04 Dec 2026, 16:31\",\"04 Dec 2026, 17:43\",,Treadmill,,,0,normal,,,2.5,900,")
        assertEquals(emptyList<DemoWorkout>(), parse(text))
        assertEquals(emptyList<DemoWorkout>(), parse(""))
    }
}
