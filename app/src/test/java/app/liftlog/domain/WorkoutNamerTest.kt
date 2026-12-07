package app.liftlog.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class WorkoutNamerTest {
    private val zone = ZoneId.of("Europe/Bratislava")

    private fun nameAt(time: String) =
        WorkoutNamer.autoName(LocalDate.of(2026, 12, 14).atTime(LocalTime.parse(time)).atZone(zone).toInstant(), zone)

    @Test
    fun boundaries_fromSpec() {
        assertEquals("Night workout", nameAt("04:59"))
        assertEquals("Morning workout", nameAt("05:00"))
        assertEquals("Morning workout", nameAt("11:59"))
        assertEquals("Afternoon workout", nameAt("12:00"))
        assertEquals("Afternoon workout", nameAt("16:59"))
        assertEquals("Evening workout", nameAt("17:00"))
        assertEquals("Evening workout", nameAt("21:59"))
        assertEquals("Night workout", nameAt("22:00"))
        assertEquals("Night workout", nameAt("00:00"))
    }

    @Test
    fun usesLocalTimeOfTheGivenZone() {
        val end = LocalDate.of(2026, 12, 14).atTime(5, 0).atZone(ZoneId.of("UTC")).toInstant()
        assertEquals("Morning workout", WorkoutNamer.autoName(end, ZoneId.of("UTC")))
        assertEquals("Afternoon workout", WorkoutNamer.autoName(end, ZoneId.of("Asia/Tokyo")))
    }

    @Test
    fun displayName_customThenAutoThenInProgress() {
        val end = LocalDate.of(2026, 12, 14).atTime(18, 30).atZone(zone).toInstant()
        assertNull(WorkoutNamer.autoName(null, zone))
        assertEquals(IN_PROGRESS_NAME, WorkoutNamer.displayName(null, null, zone))
        assertEquals("Push day", WorkoutNamer.displayName("Push day", null, zone))
        assertEquals("Evening workout", WorkoutNamer.displayName(null, end, zone))
        assertEquals("Push day", WorkoutNamer.displayName("Push day", end, zone))
    }
}
