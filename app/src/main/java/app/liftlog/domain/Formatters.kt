package app.liftlog.domain

import java.time.Duration
import java.util.Locale

/** Text formatting shared by the screens. Pure Kotlin so it can be unit-tested. */
object Formatters {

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
}
