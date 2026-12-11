package app.liftlog.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

class FormattersTest {
    private val zone = ZoneId.of("Europe/Bratislava")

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

    @Test
    fun set_weightTimesReps() {
        assertEquals("80 kg × 8", Formatters.set(80.0, 8))
        assertEquals("22.5 kg × 12", Formatters.set(22.5, 12))
    }

    @Test
    fun date_inLocalTime() {
        assertEquals("Mon 14 Dec 2026", Formatters.date(Instant.parse("2026-12-14T08:00:00Z"), zone))
        // 23:30 UTC is already the next day in Bratislava.
        assertEquals("Tue 15 Dec 2026", Formatters.date(Instant.parse("2026-12-14T23:30:00Z"), zone))
    }

    @Test
    fun timeRange_inLocalTime() {
        val start = Instant.parse("2026-12-14T07:00:00Z")
        assertEquals("08:00–09:05", Formatters.timeRange(start, start.plusSeconds(65 * 60), zone))
    }

    @Test
    fun duration_minutesAndHours() {
        assertEquals("0 min", Formatters.duration(Duration.ofSeconds(59)))
        assertEquals("45 min", Formatters.duration(Duration.ofMinutes(45)))
        assertEquals("1 h 00 min", Formatters.duration(Duration.ofMinutes(60)))
        assertEquals("1 h 05 min", Formatters.duration(Duration.ofMinutes(65)))
        assertEquals("2 h 30 min", Formatters.duration(Duration.ofMinutes(150)))
    }

    @Test
    fun shortDate_inLocalTime() {
        assertEquals("Thu 3 Dec", Formatters.shortDate(Instant.parse("2026-12-03T08:00:00Z"), zone))
        assertEquals("Fri 4 Dec", Formatters.shortDate(Instant.parse("2026-12-03T23:30:00Z"), zone))
    }

    @Test
    fun relativeDay_byLocalCalendarDate() {
        val now = Instant.parse("2026-12-14T10:00:00Z") // 11:00 in Bratislava
        assertEquals("today", Formatters.relativeDay(Instant.parse("2026-12-13T23:30:00Z"), now, zone))
        assertEquals("today", Formatters.relativeDay(now, now, zone))
        assertEquals("yesterday", Formatters.relativeDay(Instant.parse("2026-12-13T22:59:00Z"), now, zone))
        assertEquals("yesterday", Formatters.relativeDay(Instant.parse("2026-12-12T23:00:00Z"), now, zone))
        assertEquals("2 days ago", Formatters.relativeDay(Instant.parse("2026-12-12T22:59:00Z"), now, zone))
        assertEquals("10 days ago", Formatters.relativeDay(Instant.parse("2026-12-04T08:00:00Z"), now, zone))
        assertEquals("today", Formatters.relativeDay(now.plusSeconds(3600), now, zone))
    }

    @Test
    fun exerciseCount_pluralizes() {
        assertEquals("1 exercise", Formatters.exerciseCount(1))
        assertEquals("3 exercises", Formatters.exerciseCount(3))
    }
}
