package app.liftlog.domain

import java.time.Instant
import java.time.ZoneId

const val IN_PROGRESS_NAME = "Workout in progress"

/** Workout names from SPEC 3.5. The name is computed, never stored (only a custom name is). */
object WorkoutNamer {

    /** Name from the local end time, or null while the workout is still active. */
    fun autoName(endTime: Instant?, zone: ZoneId): String? {
        val hour = endTime?.atZone(zone)?.hour ?: return null
        return when (hour) {
            in 5..11 -> "Morning workout"
            in 12..16 -> "Afternoon workout"
            in 17..21 -> "Evening workout"
            else -> "Night workout"
        }
    }

    /** Custom name if set, otherwise the automatic name, otherwise "Workout in progress". */
    fun displayName(customName: String?, endTime: Instant?, zone: ZoneId): String =
        customName ?: autoName(endTime, zone) ?: IN_PROGRESS_NAME
}
