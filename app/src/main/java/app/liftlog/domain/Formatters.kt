package app.liftlog.domain

import java.math.BigDecimal
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Text formatting shared by the screens. Pure Kotlin so it can be unit-tested. UI language is English. */
object Formatters {
    private val dateFormat = DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.ENGLISH)
    private val timeFormat = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)
    private val shortDateFormat = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)

    /** Weight without unnecessary zeros: 80.0 → "80", 82.50 → "82.5", 1.25 → "1.25". */
    fun weight(kg: Double): String = BigDecimal.valueOf(kg).stripTrailingZeros().toPlainString()

    /** A logged set: "80 kg × 8" (SPEC 3.6, 4.2). */
    fun set(weightKg: Double, reps: Int): String = "${weight(weightKg)} kg × $reps"

    /** Elapsed time of the active workout: `mm:ss`, then `h:mm:ss` from one hour (SPEC 3.1). */
    fun elapsed(duration: Duration): String {
        val total = duration.seconds.coerceAtLeast(0)
        val hours = total / 3600
        val minutes = total % 3600 / 60
        val seconds = total % 60
        return if (hours > 0) {
            "%d:%02d:%02d".format(Locale.ROOT, hours, minutes, seconds)
        } else {
            "%02d:%02d".format(Locale.ROOT, minutes, seconds)
        }
    }

    /** Workout date in local time: "Mon 14 Dec 2026" (SPEC 4.1). */
    fun date(instant: Instant, zone: ZoneId): String = dateFormat.format(instant.atZone(zone))

    /** Short local date without the year: "Thu 3 Dec" (home summary). */
    fun shortDate(instant: Instant, zone: ZoneId): String = shortDateFormat.format(instant.atZone(zone))

    /**
     * How long ago [day] was, by local calendar date: "today", "yesterday", "3 days ago".
     * A day after [now] counts as "today".
     */
    fun relativeDay(day: Instant, now: Instant, zone: ZoneId): String {
        val days = ChronoUnit.DAYS.between(day.atZone(zone).toLocalDate(), now.atZone(zone).toLocalDate())
        return when {
            days <= 0 -> "today"
            days == 1L -> "yesterday"
            else -> "$days days ago"
        }
    }

    /** Local start–end time: "08:00–09:05" (SPEC 4.2). */
    fun timeRange(start: Instant, end: Instant, zone: ZoneId): String =
        "${timeFormat.format(start.atZone(zone))}–${timeFormat.format(end.atZone(zone))}"

    /** Workout duration in whole minutes: "45 min", "1 h 05 min" (SPEC 4.1). */
    fun duration(duration: Duration): String {
        val minutes = duration.toMinutes().coerceAtLeast(0)
        val hours = minutes / 60
        return if (hours > 0) "%d h %02d min".format(Locale.ROOT, hours, minutes % 60) else "$minutes min"
    }

    /** "1 exercise", "3 exercises". */
    fun exerciseCount(count: Int): String = if (count == 1) "1 exercise" else "$count exercises"
}
