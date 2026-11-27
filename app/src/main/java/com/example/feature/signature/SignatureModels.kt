package com.example.feature.signature

import java.util.Locale

data class SignaturePoint(
    val x: Float, // Normalized 0f..1f
    val y: Float, // Normalized 0f..1f
)

data class SignatureStroke(
    val points: List<SignaturePoint>,
    val colorArgb: Int = 0xFF122A76.toInt(),
    val strokeWidth: Float = 6f, // Width relative to 360px reference canvas height
)

/**
 * Pure-Kotlin JSON codec for signature strokes so serialization/deserialization works
 * identically in Android runtime and pure JVM unit tests without org.json stubs.
 */
object SignatureJsonCodec {

    fun encode(strokes: List<SignatureStroke>): String {
        val sb = StringBuilder(strokes.size * 64 + 32)
        sb.append("{\"v\":1,\"strokes\":[")
        strokes.forEachIndexed { sIdx, stroke ->
            if (sIdx > 0) sb.append(',')
            sb.append("{\"c\":").append(stroke.colorArgb)
            sb.append(",\"w\":").append(fmt(stroke.strokeWidth))
            sb.append(",\"pts\":[")
            stroke.points.forEachIndexed { pIdx, pt ->
                if (pIdx > 0) sb.append(',')
                sb.append('[').append(fmt(pt.x)).append(',').append(fmt(pt.y)).append(']')
            }
            sb.append("]}")
        }
        sb.append("]}")
        return sb.toString()
    }

    fun decode(json: String): List<SignatureStroke> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val parser = SimpleJsonReader(json)
            val root = parser.readValue() as? Map<*, *> ?: return emptyList()
            val rawStrokes = root["strokes"] as? List<*> ?: return emptyList()
            rawStrokes.mapNotNull { item ->
                val map = item as? Map<*, *> ?: return@mapNotNull null
                val colorArgb = (map["c"] as? Number)?.toInt() ?: 0xFF122A76.toInt()
                val width = (map["w"] as? Number)?.toFloat() ?: 6f
                val rawPts = map["pts"] as? List<*> ?: emptyList<Any>()
                val pts = rawPts.mapNotNull { pair ->
                    val arr = pair as? List<*> ?: return@mapNotNull null
                    if (arr.size < 2) return@mapNotNull null
                    val x = (arr[0] as? Number)?.toFloat() ?: return@mapNotNull null
                    val y = (arr[1] as? Number)?.toFloat() ?: return@mapNotNull null
                    SignaturePoint(x.coerceIn(0f, 1f), y.coerceIn(0f, 1f))
                }
                if (pts.isEmpty()) null else SignatureStroke(pts, colorArgb, width.coerceIn(1f, 36f))
            }
        }.getOrDefault(emptyList())
    }

    private fun fmt(v: Float): String = String.format(Locale.US, "%.4f", v)
}

internal class SimpleJsonReader(private val src: String) {
    private var pos = 0

    fun readValue(): Any? {
        skipWs()
        if (pos >= src.length) return null
        return when (src[pos]) {
            '{' -> readObject()
            '[' -> readArray()
            '"' -> readString()
            't', 'f' -> readBoolean()
            'n' -> readNull()
            else -> readNumber()
        }
    }

    private fun readObject(): Map<String, Any?> {
        pos++ // '{'
        val map = LinkedHashMap<String, Any?>()
        skipWs()
        if (pos < src.length && src[pos] == '}') {
            pos++
            return map
        }
        while (pos < src.length) {
            skipWs()
            val key = readString()
            skipWs()
            if (pos < src.length && src[pos] == ':') pos++
            val value = readValue()
            map[key] = value
            skipWs()
            if (pos < src.length && src[pos] == ',') {
                pos++
            } else {
                if (pos < src.length && src[pos] == '}') pos++
                break
            }
        }
        return map
    }

    private fun readArray(): List<Any?> {
        pos++ // '['
        val list = ArrayList<Any?>()
        skipWs()
        if (pos < src.length && src[pos] == ']') {
            pos++
            return list
        }
        while (pos < src.length) {
            list.add(readValue())
            skipWs()
            if (pos < src.length && src[pos] == ',') {
                pos++
            } else {
                if (pos < src.length && src[pos] == ']') pos++
                break
            }
        }
        return list
    }

    private fun readString(): String {
        if (pos < src.length && src[pos] == '"') pos++
        val sb = StringBuilder()
        while (pos < src.length) {
            val ch = src[pos++]
            if (ch == '"') break
            if (ch == '\\' && pos < src.length) {
                when (val esc = src[pos++]) {
                    '"', '\\', '/' -> sb.append(esc)
                    'b' -> sb.append('\b')
                    'f' -> sb.append('\u000C')
                    'n' -> sb.append('\n')
                    'r' -> sb.append('\r')
                    't' -> sb.append('\t')
                    'u' -> {
                        if (pos + 4 <= src.length) {
                            val hex = src.substring(pos, pos + 4)
                            sb.append(hex.toInt(16).toChar())
                            pos += 4
                        }
                    }
                    else -> sb.append(esc)
                }
            } else {
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun readBoolean(): Boolean {
        return if (src.startsWith("true", pos)) {
            pos += 4
            true
        } else if (src.startsWith("false", pos)) {
            pos += 5
            false
        } else {
            error("Invalid boolean at $pos")
        }
    }

    private fun readNull(): Any? {
        if (src.startsWith("null", pos)) {
            pos += 4
            return null
        }
        error("Invalid null at $pos")
    }

    private fun readNumber(): Number {
        val start = pos
        while (pos < src.length) {
            val c = src[pos]
            if (c.isDigit() || c == '-' || c == '+' || c == '.' || c == 'e' || c == 'E') {
                pos++
            } else {
                break
            }
        }
        val token = src.substring(start, pos)
        return if (token.contains('.') || token.contains('e') || token.contains('E')) {
            token.toDouble()
        } else {
            token.toLong()
        }
    }

    private fun skipWs() {
        while (pos < src.length && src[pos].isWhitespace()) pos++
    }
}
