package app.liftlog.domain

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.util.Locale

data class DemoSet(val weightKg: Double, val reps: Int)

data class DemoExercise(val name: String, val sets: List<DemoSet>)

data class DemoWorkout(
    val title: String?,
    val start: Instant,
    val end: Instant,
    val exercises: List<DemoExercise>,
)

/**
 * Parser for Hevy's workout CSV export, used for the bundled demo data.
 *
 * One workout = rows sharing (title, start_time). Consecutive rows of the same exercise form one
 * exercise entry, its sets ordered by `set_index`. Warm-up sets and rows without reps are skipped,
 * an empty weight counts as 0 kg. Exercises left without sets and workouts left without exercises
 * are dropped.
 */
object HevyCsv {
    private const val TITLE = "title"
    private const val START = "start_time"
    private const val END = "end_time"
    private const val EXERCISE = "exercise_title"
    private const val SET_INDEX = "set_index"
    private const val SET_TYPE = "set_type"
    private const val WEIGHT = "weight_kg"
    private const val REPS = "reps"
    private val REQUIRED = listOf(TITLE, START, END, EXERCISE, SET_INDEX, SET_TYPE, WEIGHT, REPS)

    /** Hevy writes local times like `04 Dec 2026, 16:31`. */
    private val DATE: DateTimeFormatter = DateTimeFormatterBuilder()
        .parseCaseInsensitive()
        .appendPattern("d MMM yyyy, HH:mm")
        .toFormatter(Locale.ENGLISH)

    /** Returns the workouts in [text], oldest first. Times are read as local times in [zone]. */
    fun parse(text: String, zone: ZoneId): List<DemoWorkout> {
        val records = records(text.removePrefix("\uFEFF")).filter { row -> row.any { it.isNotBlank() } }
        if (records.isEmpty()) return emptyList()
        val header = records.first().map { it.trim() }
        val column = REQUIRED.associateWith { name ->
            header.indexOf(name).also { require(it >= 0) { "Missing CSV column: $name" } }
        }
        fun List<String>.field(name: String): String = getOrElse(column.getValue(name)) { "" }.trim()

        val rowsByWorkout = LinkedHashMap<Pair<String, String>, MutableList<List<String>>>()
        for (row in records.drop(1)) {
            rowsByWorkout.getOrPut(row.field(TITLE) to row.field(START)) { mutableListOf() }.add(row)
        }

        return rowsByWorkout.map { (key, rows) ->
            val (title, start) = key
            val exercises = mutableListOf<DemoExercise>()
            var name: String? = null
            var group = mutableListOf<List<String>>()
            fun flush() {
                val sets = group
                    .filter { !it.field(SET_TYPE).equals("warmup", ignoreCase = true) }
                    .mapNotNull { row ->
                        val reps = row.field(REPS).toIntOrNull() ?: return@mapNotNull null
                        val weight = row.field(WEIGHT).toDoubleOrNull() ?: 0.0
                        (row.field(SET_INDEX).toIntOrNull() ?: Int.MAX_VALUE) to DemoSet(weight, reps)
                    }
                    .sortedBy { it.first }
                    .map { it.second }
                val current = name
                if (current != null && sets.isNotEmpty()) exercises += DemoExercise(current, sets)
            }
            for (row in rows) {
                val exercise = row.field(EXERCISE)
                if (exercise != name) {
                    flush()
                    name = exercise
                    group = mutableListOf()
                }
                group += row
            }
            flush()
            DemoWorkout(
                title = title.ifBlank { null },
                start = instant(start, zone),
                end = instant(rows.first().field(END), zone),
                exercises = exercises,
            )
        }
            .filter { it.exercises.isNotEmpty() }
            .sortedBy { it.start }
    }

    private fun instant(value: String, zone: ZoneId): Instant =
        LocalDateTime.parse(value, DATE).atZone(zone).toInstant()

    /** Splits CSV [text] into records: comma separated, `"` quoting with `""` escapes, quoted newlines allowed. */
    internal fun records(text: String): List<List<String>> {
        val records = mutableListOf<List<String>>()
        var fields = mutableListOf<String>()
        val field = StringBuilder()
        var quoted = false
        var i = 0
        while (i < text.length) {
            val c = text[i]
            when {
                quoted && c == '"' && text.getOrNull(i + 1) == '"' -> { field.append('"'); i++ }
                c == '"' -> quoted = !quoted
                quoted -> field.append(c)
                c == ',' -> { fields += field.toString(); field.clear() }
                c == '\r' -> Unit
                c == '\n' -> {
                    fields += field.toString(); field.clear()
                    records += fields
                    fields = mutableListOf()
                }
                else -> field.append(c)
            }
            i++
        }
        if (field.isNotEmpty() || fields.isNotEmpty()) {
            fields += field.toString()
            records += fields
        }
        return records
    }
}
