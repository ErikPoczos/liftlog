package app.liftlog.domain

import java.math.BigDecimal
import java.time.Duration
import java.util.Locale

/** Text formatting shared by the screens. Pure Kotlin so it can be unit-tested. */
object Formatters {

    /** Weight without unnecessary zeros: 80.0 → "80", 82.50 → "82.5", 1.25 → "1.25". */
    fun weight(kg: Double): String = BigDecimal.valueOf(kg).stripTrailingZeros().toPlainString()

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
