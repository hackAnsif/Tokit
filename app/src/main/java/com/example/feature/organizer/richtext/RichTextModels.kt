package com.example.feature.organizer.richtext

import com.example.feature.signature.SimpleJsonReader
import java.util.Locale

enum class RichHeading(val label: String, val scaleSp: Int) {
    PARAGRAPH("Normal", 0),
    H1("H1", 26),
    H2("H2", 22),
    H3("H3", 19),
}

enum class RichAlignment(val label: String) {
    LEFT("Left"),
    CENTER("Center"),
    RIGHT("Right"),
    JUSTIFY("Justify"),
}

enum class RichFontFamily(val label: String, val cssFamily: String) {
    SANS_SERIF("Sans", "sans-serif, system-ui"),
    SERIF("Serif", "Georgia, serif"),
    MONOSPACE("Mono", "monospace"),
}

enum class RichListType {
    NONE,
    BULLET,
    NUMBERED,
}

data class RichSpan(
    val start: Int,
    val end: Int,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val strikethrough: Boolean = false,
    val fontSizeSp: Int? = null,
    val textColorArgb: Int? = null,
    val highlightColorArgb: Int? = null,
) {
    fun hasAnyStyle(): Boolean =
        bold || italic || underline || strikethrough || fontSizeSp != null || textColorArgb != null || highlightColorArgb != null

    fun sameStyleAs(other: RichSpan): Boolean =
        bold == other.bold &&
            italic == other.italic &&
            underline == other.underline &&
            strikethrough == other.strikethrough &&
            fontSizeSp == other.fontSizeSp &&
            textColorArgb == other.textColorArgb &&
            highlightColorArgb == other.highlightColorArgb
}

data class RichParagraphStyle(
    val paragraphIndex: Int,
    val heading: RichHeading = RichHeading.PARAGRAPH,
    val alignment: RichAlignment = RichAlignment.LEFT,
    val listType: RichListType = RichListType.NONE,
    val indentLevel: Int = 0,
    val lineSpacingMultiplier: Float? = null,
) {
    fun isDefault(): Boolean =
        heading == RichHeading.PARAGRAPH &&
            alignment == RichAlignment.LEFT &&
            listType == RichListType.NONE &&
            indentLevel == 0 &&
            lineSpacingMultiplier == null
}

data class RichDocument(
    val version: Int = 1,
    val text: String = "",
    val spans: List<RichSpan> = emptyList(),
    val paragraphs: List<RichParagraphStyle> = emptyList(),
    val defaultFontFamily: RichFontFamily = RichFontFamily.SANS_SERIF,
    val defaultFontSizeSp: Int = 16,
    val defaultLineSpacing: Float = 1.35f,
)

/**
 * Pure-Kotlin JSON codec for RichDocument.
 * Safe for Malayalam, emojis, UTF-16 surrogates, and pure JVM unit tests (no org.json dependency).
 */
object RichDocumentCodec {

    fun encode(doc: RichDocument): String {
        val sb = StringBuilder(doc.text.length * 2 + 128)
        sb.append('{')
        sb.append("\"v\":").append(doc.version)
        sb.append(",\"text\":"); appendJsonString(sb, doc.text)
        sb.append(",\"font\":"); appendJsonString(sb, doc.defaultFontFamily.name)
        sb.append(",\"fontSize\":").append(doc.defaultFontSizeSp)
        sb.append(",\"lineSpacing\":").append(String.format(Locale.US, "%.2f", doc.defaultLineSpacing))
        sb.append(",\"spans\":[")
        doc.spans.forEachIndexed { idx, s ->
            if (idx > 0) sb.append(',')
            sb.append("{\"s\":").append(s.start)
            sb.append(",\"e\":").append(s.end)
            if (s.bold) sb.append(",\"b\":true")
            if (s.italic) sb.append(",\"i\":true")
            if (s.underline) sb.append(",\"u\":true")
            if (s.strikethrough) sb.append(",\"st\":true")
            s.fontSizeSp?.let { sb.append(",\"fs\":").append(it) }
            s.textColorArgb?.let { sb.append(",\"tc\":").append(it) }
            s.highlightColorArgb?.let { sb.append(",\"hc\":").append(it) }
            sb.append('}')
        }
        sb.append("],\"paragraphs\":[")
        doc.paragraphs.filterNot { it.isDefault() }.forEachIndexed { idx, p ->
            if (idx > 0) sb.append(',')
            sb.append("{\"idx\":").append(p.paragraphIndex)
            if (p.heading != RichHeading.PARAGRAPH) {
                sb.append(",\"h\":"); appendJsonString(sb, p.heading.name)
            }
            if (p.alignment != RichAlignment.LEFT) {
                sb.append(",\"al\":"); appendJsonString(sb, p.alignment.name)
            }
            if (p.listType != RichListType.NONE) {
                sb.append(",\"lt\":"); appendJsonString(sb, p.listType.name)
            }
            if (p.indentLevel != 0) {
                sb.append(",\"in\":").append(p.indentLevel)
            }
            p.lineSpacingMultiplier?.let {
                sb.append(",\"ls\":").append(String.format(Locale.US, "%.2f", it))
            }
            sb.append('}')
        }
        sb.append("]}")
        return sb.toString()
    }

    fun decode(json: String, fallbackPlainText: String = ""): RichDocument {
        if (json.isBlank()) return RichDocument(text = fallbackPlainText)
        return runCatching {
            val root = SimpleJsonReader(json).readValue() as? Map<*, *>
                ?: return RichDocument(text = fallbackPlainText)
            val version = (root["v"] as? Number)?.toInt() ?: 1
            val text = (root["text"] as? String) ?: fallbackPlainText
            val fontName = root["font"] as? String
            val fontFamily = RichFontFamily.entries.firstOrNull { it.name == fontName } ?: RichFontFamily.SANS_SERIF
            val fontSize = ((root["fontSize"] as? Number)?.toInt() ?: 16).coerceIn(12, 32)
            val lineSpacing = ((root["lineSpacing"] as? Number)?.toFloat() ?: 1.35f).coerceIn(1.0f, 2.5f)
            val maxLen = text.length

            val spans = (root["spans"] as? List<*>)?.mapNotNull { raw ->
                val m = raw as? Map<*, *> ?: return@mapNotNull null
                val start = ((m["s"] as? Number)?.toInt() ?: 0).coerceIn(0, maxLen)
                val end = ((m["e"] as? Number)?.toInt() ?: 0).coerceIn(0, maxLen)
                if (end <= start) return@mapNotNull null
                val span = RichSpan(
                    start = start,
                    end = end,
                    bold = (m["b"] as? Boolean) ?: false,
                    italic = (m["i"] as? Boolean) ?: false,
                    underline = (m["u"] as? Boolean) ?: false,
                    strikethrough = (m["st"] as? Boolean) ?: false,
                    fontSizeSp = (m["fs"] as? Number)?.toInt()?.coerceIn(10, 42),
                    textColorArgb = (m["tc"] as? Number)?.toInt(),
                    highlightColorArgb = (m["hc"] as? Number)?.toInt(),
                )
                if (span.hasAnyStyle()) span else null
            }.orEmpty()

            val paragraphs = (root["paragraphs"] as? List<*>)?.mapNotNull { raw ->
                val m = raw as? Map<*, *> ?: return@mapNotNull null
                val idx = (m["idx"] as? Number)?.toInt() ?: return@mapNotNull null
                if (idx < 0) return@mapNotNull null
                val heading = RichHeading.entries.firstOrNull { it.name == (m["h"] as? String) } ?: RichHeading.PARAGRAPH
                val align = RichAlignment.entries.firstOrNull { it.name == (m["al"] as? String) } ?: RichAlignment.LEFT
                val listType = RichListType.entries.firstOrNull { it.name == (m["lt"] as? String) } ?: RichListType.NONE
                val indent = ((m["in"] as? Number)?.toInt() ?: 0).coerceIn(0, 6)
                val ls = (m["ls"] as? Number)?.toFloat()?.coerceIn(1.0f, 2.5f)
                RichParagraphStyle(idx, heading, align, listType, indent, ls).takeUnless { it.isDefault() }
            }.orEmpty()

            RichDocument(
                version = version,
                text = text,
                spans = spans,
                paragraphs = paragraphs,
                defaultFontFamily = fontFamily,
                defaultFontSizeSp = fontSize,
                defaultLineSpacing = lineSpacing,
            )
        }.getOrElse { RichDocument(text = fallbackPlainText) }
    }

    private fun appendJsonString(sb: StringBuilder, value: String) {
        sb.append('"')
        for (ch in value) {
            when (ch) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> {
                    if (ch.code < 0x20) {
                        sb.append(String.format(Locale.US, "\\u%04x", ch.code))
                    } else {
                        sb.append(ch)
                    }
                }
            }
        }
        sb.append('"')
    }
}
