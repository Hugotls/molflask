package com.hugoapps.labbench.domain.units

sealed class ParseResult<out T> {
    data class Success<T>(val value: T) : ParseResult<T>()
    data class Error(val message: String) : ParseResult<Nothing>()

    fun getOrNull(): T? = (this as? Success)?.value
}

object NumberParser {
    // Matches optional sign, digits, optional single decimal separator ('.' or ','), and digits.
    // Rejects thousands separators (multiple dots/commas), spaces inside numbers, and scientific notation with multiple separators.
    private val SIMPLE_DECIMAL_REGEX = Regex("""^[+-]?(\d+([.,]\d+)?|[.,]\d+)([eE][+-]?\d+)?$""")

    /**
     * Parses a user-entered decimal string accepting either '.' or ',' as the decimal separator.
     * Rejects empty/blank strings, thousands separators, NaN, and Infinity.
     */
    fun parseDouble(raw: String): ParseResult<Double> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            return ParseResult.Error("Value cannot be empty.")
        }
        if (!SIMPLE_DECIMAL_REGEX.matches(trimmed)) {
            return ParseResult.Error("Invalid number format: '$raw'. Use a single '.' or ',' as decimal separator.")
        }
        val normalized = trimmed.replace(',', '.')
        val number = normalized.toDoubleOrNull()
            ?: return ParseResult.Error("Invalid number: '$raw'.")
        if (!number.isFinite()) {
            return ParseResult.Error("Value must be finite.")
        }
        return ParseResult.Success(number)
    }

    /**
     * Parses a strictly positive (> 0) number.
     */
    fun parsePositiveDouble(raw: String, fieldName: String = "Value"): ParseResult<Double> {
        return when (val res = parseDouble(raw)) {
            is ParseResult.Error -> res
            is ParseResult.Success -> {
                if (res.value <= 0.0) {
                    ParseResult.Error("$fieldName must be greater than 0.")
                } else {
                    res
                }
            }
        }
    }

    /**
     * Parses a non-negative (>= 0) number.
     */
    fun parseNonNegativeDouble(raw: String, fieldName: String = "Value"): ParseResult<Double> {
        return when (val res = parseDouble(raw)) {
            is ParseResult.Error -> res
            is ParseResult.Success -> {
                if (res.value < 0.0) {
                    ParseResult.Error("$fieldName cannot be negative.")
                } else if (res.value == 0.0) {
                    ParseResult.Success(0.0)
                } else {
                    res
                }
            }
        }
    }
}
