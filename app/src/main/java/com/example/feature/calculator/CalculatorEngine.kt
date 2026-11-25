package com.example.feature.calculator

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.time.LocalDate
import java.time.Period
import java.time.temporal.ChronoUnit
import kotlin.math.abs

enum class ConverterCategory(val label: String) {
    LENGTH("Length"),
    WEIGHT("Weight"),
    TEMPERATURE("Temperature"),
    STORAGE("Storage"),
}

data class UnitOption(
    val id: String,
    val label: String,
    val symbol: String,
    val factorToBase: Double, // base: meter, gram, byte; unused for temperature
)

data class DateDiffResult(
    val totalDays: Long,
    val years: Int,
    val months: Int,
    val days: Int,
    val totalWeeks: Long,
    val remainingDaysAfterWeeks: Long,
)

object CalculatorEngine {

    private val mathContext = MathContext(15, RoundingMode.HALF_UP)

    val lengthUnits = listOf(
        UnitOption("mm", "Millimeter", "mm", 0.001),
        UnitOption("cm", "Centimeter", "cm", 0.01),
        UnitOption("m", "Meter", "m", 1.0),
        UnitOption("km", "Kilometer", "km", 1000.0),
        UnitOption("in", "Inch", "in", 0.0254),
        UnitOption("ft", "Foot", "ft", 0.3048),
        UnitOption("mi", "Mile", "mi", 1609.344),
    )

    val weightUnits = listOf(
        UnitOption("mg", "Milligram", "mg", 0.001),
        UnitOption("g", "Gram", "g", 1.0),
        UnitOption("kg", "Kilogram", "kg", 1000.0),
        UnitOption("lb", "Pound", "lb", 453.59237),
    )

    val temperatureUnits = listOf(
        UnitOption("c", "Celsius", "°C", 1.0),
        UnitOption("f", "Fahrenheit", "°F", 1.0),
        UnitOption("k", "Kelvin", "K", 1.0),
    )

    val storageUnits = listOf(
        UnitOption("b", "Byte", "B", 1.0),
        UnitOption("kb", "Kilobyte (1024 B)", "KB", 1024.0),
        UnitOption("mb", "Megabyte (1024 KB)", "MB", 1024.0 * 1024.0),
        UnitOption("gb", "Gigabyte (1024 MB)", "GB", 1024.0 * 1024.0 * 1024.0),
        UnitOption("tb", "Terabyte (1024 GB)", "TB", 1024.0 * 1024.0 * 1024.0 * 1024.0),
    )

    fun unitsFor(category: ConverterCategory): List<UnitOption> = when (category) {
        ConverterCategory.LENGTH -> lengthUnits
        ConverterCategory.WEIGHT -> weightUnits
        ConverterCategory.TEMPERATURE -> temperatureUnits
        ConverterCategory.STORAGE -> storageUnits
    }

    fun convert(category: ConverterCategory, value: Double, from: UnitOption, to: UnitOption): Double {
        if (from.id == to.id) return value
        return if (category == ConverterCategory.TEMPERATURE) {
            val celsius = when (from.id) {
                "c" -> value
                "f" -> (value - 32.0) * 5.0 / 9.0
                "k" -> value - 273.15
                else -> value
            }
            when (to.id) {
                "c" -> celsius
                "f" -> celsius * 9.0 / 5.0 + 32.0
                "k" -> celsius + 273.15
                else -> celsius
            }
        } else {
            val baseValue = value * from.factorToBase
            baseValue / to.factorToBase
        }
    }

    fun formatNumber(value: Double): String {
        if (value.isNaN() || value.isInfinite()) return "Error"
        val bd = BigDecimal.valueOf(value).setScale(8, RoundingMode.HALF_UP).stripTrailingZeros()
        return bd.toPlainString()
    }

    fun dateDifference(start: LocalDate, end: LocalDate): DateDiffResult {
        val (first, second) = if (start.isAfter(end)) end to start else start to end
        val totalDays = abs(ChronoUnit.DAYS.between(first, second))
        val period = Period.between(first, second)
        return DateDiffResult(
            totalDays = totalDays,
            years = period.years,
            months = period.months,
            days = period.days,
            totalWeeks = totalDays / 7L,
            remainingDaysAfterWeeks = totalDays % 7L,
        )
    }

    /**
     * Evaluates arithmetic expressions supporting +, -, *, /, ×, ÷, %, parentheses, and decimals.
     */
    fun evaluateExpression(raw: String): Result<BigDecimal> {
        val expr = raw
            .replace("×", "*")
            .replace("÷", "/")
            .replace(" ", "")
        if (expr.isEmpty()) return Result.failure(IllegalArgumentException("Empty expression"))
        return runCatching {
            val parser = Parser(expr)
            val result = parser.parseExpression()
            if (!parser.isAtEnd()) error("Unexpected character '${parser.peek()}'")
            result.stripTrailingZeros()
        }
    }

    fun formatBigDecimal(bd: BigDecimal): String {
        val rounded = bd.round(MathContext(12, RoundingMode.HALF_UP)).stripTrailingZeros()
        return if (rounded.compareTo(BigDecimal.ZERO) == 0) "0" else rounded.toPlainString()
    }

    private class Parser(private val s: String) {
        private var pos = 0

        fun isAtEnd(): Boolean = pos >= s.length
        fun peek(): Char = if (pos < s.length) s[pos] else '\u0000'

        fun parseExpression(): BigDecimal {
            var left = parseTerm()
            while (pos < s.length && (s[pos] == '+' || s[pos] == '-')) {
                val op = s[pos++]
                val right = parseTerm()
                left = if (op == '+') left.add(right, mathContext) else left.subtract(right, mathContext)
            }
            return left
        }

        private fun parseTerm(): BigDecimal {
            var left = parsePostfix()
            while (pos < s.length && (s[pos] == '*' || s[pos] == '/')) {
                val op = s[pos++]
                val right = parsePostfix()
                if (op == '*') {
                    left = left.multiply(right, mathContext)
                } else {
                    if (right.compareTo(BigDecimal.ZERO) == 0) error("Cannot divide by zero")
                    left = left.divide(right, mathContext)
                }
            }
            return left
        }

        private fun parsePostfix(): BigDecimal {
            var value = parsePrimary()
            while (pos < s.length && s[pos] == '%') {
                pos++
                value = value.divide(BigDecimal("100"), mathContext)
            }
            return value
        }

        private fun parsePrimary(): BigDecimal {
            if (pos >= s.length) error("Unexpected end of expression")
            val ch = s[pos]
            if (ch == '+') {
                pos++
                return parsePostfix()
            }
            if (ch == '-') {
                pos++
                return parsePostfix().negate()
            }
            if (ch == '(') {
                pos++
                val inner = parseExpression()
                if (pos >= s.length || s[pos] != ')') error("Missing closing ')'")
                pos++
                return inner
            }
            val start = pos
            var hasDot = false
            while (pos < s.length && (s[pos].isDigit() || (s[pos] == '.' && !hasDot))) {
                if (s[pos] == '.') hasDot = true
                pos++
            }
            if (start == pos) error("Unexpected '${s[pos]}'")
            return BigDecimal(s.substring(start, pos))
        }
    }
}
