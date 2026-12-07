package app.liftlog.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Duration

class FormattersTest {
    @Test
    fun elapsed_minutesThenHours() {
        assertEquals("00:00", Formatters.elapsed(Duration.ZERO))
        assertEquals("00:07", Formatters.elapsed(Duration.ofSeconds(7)))
        assertEquals("59:59", Formatters.elapsed(Duration.ofSeconds(3599)))
        assertEquals("1:00:00", Formatters.elapsed(Duration.ofHours(1)))
        assertEquals("1:05:09", Formatters.elapsed(Duration.ofSeconds(3909)))
        assertEquals("00:00", Formatters.elapsed(Duration.ofSeconds(-5)))
    }

    @Test
    fun weight_dropsTrailingZeros() {
        assertEquals("80", Formatters.weight(80.0))
        assertEquals("82.5", Formatters.weight(82.5))
        assertEquals("1.25", Formatters.weight(1.25))
        assertEquals("0", Formatters.weight(0.0))
        assertEquals("100", Formatters.weight(100.0))
        assertEquals("999.99", Formatters.weight(999.99))
    }
}
