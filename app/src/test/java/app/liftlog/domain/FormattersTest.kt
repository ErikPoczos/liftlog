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
}
