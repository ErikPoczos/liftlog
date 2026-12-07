package app.liftlog.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InputValidatorTest {
    @Test
    fun name_isTrimmed_blankIsNull() {
        assertEquals("Squat", InputValidator.normalizeName("  Squat "))
        assertEquals(null, InputValidator.normalizeName("   "))
    }

    @Test
    fun weight_acceptsDotAndComma() {
        assertEquals(Parsed.Value(82.5), InputValidator.parseWeight("82.5"))
        assertEquals(Parsed.Value(82.5), InputValidator.parseWeight("82,5"))
        assertEquals(Parsed.Value(0.0), InputValidator.parseWeight("0"))
        assertEquals(Parsed.Value(999.99), InputValidator.parseWeight("999.99"))
        assertEquals(Parsed.Value(80.0), InputValidator.parseWeight("80.000"))
        assertEquals(Parsed.Empty, InputValidator.parseWeight(" "))
    }

    @Test
    fun weight_rejectsInvalid() {
        listOf("1000", "-1", "1.255", "abc", "1,2,3").forEach {
            assertTrue(it, InputValidator.parseWeight(it) is Parsed.Error)
        }
    }

    @Test
    fun reps_rangeAndWholeNumbers() {
        assertEquals(Parsed.Value(1), InputValidator.parseReps("1"))
        assertEquals(Parsed.Value(999), InputValidator.parseReps("999"))
        assertEquals(Parsed.Empty, InputValidator.parseReps(""))
        listOf("0", "1000", "2.5", "x").forEach {
            assertTrue(it, InputValidator.parseReps(it) is Parsed.Error)
        }
    }
}
