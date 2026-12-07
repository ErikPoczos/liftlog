package app.liftlog.domain

import java.math.BigDecimal

const val MAX_WEIGHT_KG = 999.99
const val WEIGHT_DECIMALS = 2
const val MAX_REPS = 999

/** Result of parsing user input: a value, an empty field, or an error message for the field. */
sealed interface Parsed<out T> {
    data class Value<T>(val value: T) : Parsed<T>
    data object Empty : Parsed<Nothing>
    data class Error(val message: String) : Parsed<Nothing>
}

/** Pure validation rules from SPEC 2.2 and 3.3. */
object InputValidator {

    /** Trimmed exercise name, or null if it is blank. */
    fun normalizeName(raw: String): String? = raw.trim().takeIf { it.isNotEmpty() }

    /** Weight in kg: 0–999.99, at most 2 decimals, `.` or `,` as decimal separator. */
    fun parseWeight(text: String): Parsed<Double> {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return Parsed.Empty
        val number = trimmed.replace(',', '.').toBigDecimalOrNull()
            ?: return Parsed.Error("Enter a number")
        if (number.signum() < 0) return Parsed.Error("Can't be negative")
        if (number.stripTrailingZeros().scale() > WEIGHT_DECIMALS) return Parsed.Error("Max $WEIGHT_DECIMALS decimals")
        if (number > BigDecimal.valueOf(MAX_WEIGHT_KG)) return Parsed.Error("Max 999.99 kg")
        return Parsed.Value(number.toDouble())
    }

    /** Reps: whole number 1–999. */
    fun parseReps(text: String): Parsed<Int> {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return Parsed.Empty
        val number = trimmed.toIntOrNull() ?: return Parsed.Error("Whole number")
        if (number < 1) return Parsed.Error("At least 1")
        if (number > MAX_REPS) return Parsed.Error("Max $MAX_REPS")
        return Parsed.Value(number)
    }
}
