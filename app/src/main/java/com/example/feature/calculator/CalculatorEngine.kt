package com.example.feature.calculator

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.time.LocalDate
import java.time.Period
import java.time.temporal.ChronoUnit
import kotlin.math.PI
import kotlin.math.E
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.cosh
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.math.tanh

enum class AngleMode(val label: String) {
    DEG("DEG"),
    RAD("RAD"),
}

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

    /**
     * Evaluates scientific expressions supporting trig (DEG/RAD), inverse trig, hyperbolic,
     * log10, ln, sqrt, cbrt, powers (^), factorial (!), percent (%), mod, constants (π, e),
     * scientific notation (e.g. 1.5E-4), parentheses, and implicit multiplication.
     */
    fun evaluateScientific(raw: String, angleMode: AngleMode): Result<Double> {
        val normalized = raw
            .replace("×", "*")
            .replace("÷", "/")
            .replace("−", "-")
            .replace("²", "^2")
            .replace("³", "^3")
            .replace("√(", "sqrt(")
            .replace("√", "sqrt")
            .replace("∛(", "cbrt(")
            .replace("∛", "cbrt")
            .replace("π", "pi")
            .replace(" ", "")
        if (normalized.isEmpty()) return Result.failure(IllegalArgumentException("Empty expression"))
        return runCatching {
            val parser = ScientificParser(normalized, angleMode)
            val value = parser.parseExpression()
            if (!parser.isAtEnd()) error("Unexpected '${parser.peek()}'")
            if (value.isNaN() || value.isInfinite()) error("Result out of range")
            // Snap near-zero floating point artifacts (e.g. sin(pi) = 1.22e-16) cleanly
            if (abs(value) < 1e-12) 0.0 else value
        }
    }

    fun formatScientificResult(value: Double): String {
        if (value.isNaN() || value.isInfinite()) return "Error"
        val clean = if (abs(value) < 1e-12) 0.0 else value
        if (clean == 0.0) return "0"
        val absVal = abs(clean)
        return if (absVal >= 1e12 || (absVal > 0.0 && absVal < 1e-7)) {
            String.format(java.util.Locale.US, "%.8E", clean)
                .replace(Regex("0+E"), "E")
                .replace(".E", "E")
        } else {
            val rounded = BigDecimal.valueOf(clean)
                .round(MathContext(12, RoundingMode.HALF_UP))
                .stripTrailingZeros()
            if (rounded.compareTo(BigDecimal.ZERO) == 0) "0" else rounded.toPlainString()
        }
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

    private class ScientificParser(
        private val s: String,
        private val angleMode: AngleMode,
    ) {
        private var pos = 0

        fun isAtEnd(): Boolean = pos >= s.length
        fun peek(): Char = if (pos < s.length) s[pos] else '\u0000'

        fun parseExpression(): Double {
            var left = parseTerm()
            while (pos < s.length && (s[pos] == '+' || s[pos] == '-')) {
                val op = s[pos++]
                val right = parseTerm()
                left = if (op == '+') left + right else left - right
                ensureFinite(left)
            }
            return left
        }

        private fun parseTerm(): Double {
            var left = parseUnaryAndPower()
            while (pos < s.length) {
                when {
                    s[pos] == '*' -> {
                        pos++
                        left *= parseUnaryAndPower()
                        ensureFinite(left)
                    }
                    s[pos] == '/' -> {
                        pos++
                        val right = parseUnaryAndPower()
                        if (right == 0.0) error("Cannot divide by zero")
                        left /= right
                        ensureFinite(left)
                    }
                    s.startsWith("mod", pos, ignoreCase = true) -> {
                        pos += 3
                        val right = parseUnaryAndPower()
                        if (right == 0.0) error("Modulo by zero")
                        left %= right
                        ensureFinite(left)
                    }
                    startsImplicitMultiply() -> {
                        left *= parseUnaryAndPower()
                        ensureFinite(left)
                    }
                    else -> break
                }
            }
            return left
        }

        private fun startsImplicitMultiply(): Boolean {
            if (pos >= s.length) return false
            val c = s[pos]
            if (c == '(') return true
            if (c.isLetter() && !s.startsWith("mod", pos, ignoreCase = true)) return true
            return false
        }

        private fun parseUnaryAndPower(): Double {
            if (pos < s.length && s[pos] == '+') {
                pos++
                return parseUnaryAndPower()
            }
            if (pos < s.length && s[pos] == '-') {
                pos++
                return -parseUnaryAndPower()
            }
            val base = parsePostfix()
            if (pos < s.length && s[pos] == '^') {
                pos++
                val exponent = parseUnaryAndPower()
                if (base == 0.0 && exponent < 0.0) error("Zero cannot be raised to a negative power")
                val res = base.pow(exponent)
                if (res.isNaN()) error("Invalid power operation")
                ensureFinite(res)
                return res
            }
            return base
        }

        private fun parsePostfix(): Double {
            var value = parsePrimary()
            while (pos < s.length) {
                when (s[pos]) {
                    '!' -> {
                        pos++
                        value = factorial(value)
                    }
                    '%' -> {
                        pos++
                        value /= 100.0
                    }
                    else -> break
                }
            }
            return value
        }

        private fun parsePrimary(): Double {
            if (pos >= s.length) error("Unexpected end of expression")
            val ch = s[pos]
            if (ch == '(') {
                pos++
                val inner = parseExpression()
                if (pos >= s.length || s[pos] != ')') error("Missing closing ')'")
                pos++
                return inner
            }
            if (ch.isDigit() || ch == '.') {
                return parseNumber()
            }
            if (ch.isLetter()) {
                val start = pos
                while (pos < s.length && (s[pos].isLetterOrDigit())) {
                    pos++
                }
                val ident = s.substring(start, pos).lowercase()
                return when (ident) {
                    "pi" -> PI
                    "e" -> E
                    else -> {
                        val arg = if (pos < s.length && s[pos] == '(') {
                            pos++
                            val inner = parseExpression()
                            if (pos >= s.length || s[pos] != ')') error("Missing ')' after $ident")
                            pos++
                            inner
                        } else {
                            parseUnaryAndPower()
                        }
                        applyFunction(ident, arg)
                    }
                }
            }
            error("Unexpected '$ch'")
        }

        private fun parseNumber(): Double {
            val start = pos
            var hasDot = false
            while (pos < s.length && (s[pos].isDigit() || (s[pos] == '.' && !hasDot))) {
                if (s[pos] == '.') hasDot = true
                pos++
            }
            // Scientific notation exponent e.g. 1.5E-4 or 2e5 (only if followed by [+-]?digit)
            if (pos < s.length && (s[pos] == 'E' || s[pos] == 'e')) {
                val expPos = pos
                var look = pos + 1
                if (look < s.length && (s[look] == '+' || s[look] == '-')) look++
                if (look < s.length && s[look].isDigit()) {
                    pos = look
                    while (pos < s.length && s[pos].isDigit()) pos++
                } else {
                    pos = expPos
                }
            }
            val token = s.substring(start, pos)
            val parsed = token.toDoubleOrNull() ?: error("Invalid number '$token'")
            ensureFinite(parsed)
            return parsed
        }

        private fun applyFunction(name: String, x: Double): Double {
            val result = when (name) {
                "sin" -> sin(toRadiansIfDeg(x))
                "cos" -> cos(toRadiansIfDeg(x))
                "tan" -> {
                    val rad = toRadiansIfDeg(x)
                    val c = cos(rad)
                    if (abs(c) < 1e-12) error("tan is undefined at ${if (angleMode == AngleMode.DEG) "90°" else "π/2"}")
                    sin(rad) / c
                }
                "asin" -> {
                    if (x < -1.0 || x > 1.0) error("asin domain is [-1, 1]")
                    fromRadiansIfDeg(asin(x))
                }
                "acos" -> {
                    if (x < -1.0 || x > 1.0) error("acos domain is [-1, 1]")
                    fromRadiansIfDeg(acos(x))
                }
                "atan" -> fromRadiansIfDeg(atan(x))
                "sinh" -> sinh(x)
                "cosh" -> cosh(x)
                "tanh" -> tanh(x)
                "log", "log10" -> {
                    if (x <= 0.0) error("Logarithm requires positive input")
                    log10(x)
                }
                "ln" -> {
                    if (x <= 0.0) error("Natural log requires positive input")
                    ln(x)
                }
                "sqrt" -> {
                    if (x < 0.0) error("Square root of negative number")
                    sqrt(x)
                }
                "cbrt" -> cbrt(x)
                "abs" -> abs(x)
                "exp" -> exp(x)
                else -> error("Unknown function '$name'")
            }
            ensureFinite(result)
            return result
        }

        private fun factorial(v: Double): Double {
            if (v < 0.0 || v.isNaN() || v.isInfinite()) error("Factorial requires a non-negative integer")
            val rounded = round(v)
            if (abs(v - rounded) > 1e-9 || floor(rounded) != rounded) {
                error("Factorial requires an integer")
            }
            val n = rounded.toInt()
            if (n > 170) error("Factorial overflow (max 170!)")
            var acc = 1.0
            for (i in 2..n) {
                acc *= i
            }
            ensureFinite(acc)
            return acc
        }

        private fun toRadiansIfDeg(v: Double): Double =
            if (angleMode == AngleMode.DEG) Math.toRadians(v) else v

        private fun fromRadiansIfDeg(rad: Double): Double =
            if (angleMode == AngleMode.DEG) Math.toDegrees(rad) else rad

        private fun ensureFinite(v: Double) {
            if (v.isNaN() || v.isInfinite()) error("Result out of range")
        }
    }
}
