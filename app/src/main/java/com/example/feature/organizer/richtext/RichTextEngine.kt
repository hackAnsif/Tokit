package com.example.feature.organizer.richtext

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.ParagraphStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.unit.sp
import kotlin.math.max
import kotlin.math.min

data class TypingFormat(
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val strikethrough: Boolean = false,
    val fontSizeSp: Int? = null,
    val textColorArgb: Int? = null,
    val highlightColorArgb: Int? = null,
) {
    fun toSpan(start: Int, end: Int): RichSpan = RichSpan(
        start = start,
        end = end,
        bold = bold,
        italic = italic,
        underline = underline,
        strikethrough = strikethrough,
        fontSizeSp = fontSizeSp,
        textColorArgb = textColorArgb,
        highlightColorArgb = highlightColorArgb,
    )

    fun hasAnyStyle(): Boolean =
        bold || italic || underline || strikethrough || fontSizeSp != null || textColorArgb != null || highlightColorArgb != null
}

object RichTextEngine {

    /**
     * Computes character-range paragraphs in [text]. Always returns at least one range (even for empty text).
     */
    fun paragraphRanges(text: String): List<IntRange> {
        val result = mutableListOf<IntRange>()
        var start = 0
        for (i in text.indices) {
            if (text[i] == '\n') {
                result.add(start until i)
                start = i + 1
            }
        }
        result.add(start until text.length)
        return result
    }

    fun paragraphIndicesForSelection(text: String, selStart: Int, selEnd: Int): IntRange {
        val safeStart = min(selStart, selEnd).coerceIn(0, text.length)
        val safeEnd = max(selStart, selEnd).coerceIn(0, text.length)
        val ranges = paragraphRanges(text)
        var firstIdx = 0
        var lastIdx = ranges.lastIndex
        for ((idx, range) in ranges.withIndex()) {
            if (safeStart >= range.first && safeStart <= range.last + 1) {
                firstIdx = idx
                break
            }
        }
        for ((idx, range) in ranges.withIndex()) {
            val endCompare = if (safeEnd > safeStart && safeEnd == range.first && idx > firstIdx) false else true
            if (endCompare && safeEnd >= range.first && safeEnd <= range.last + 1) {
                lastIdx = idx
            }
        }
        return firstIdx..max(firstIdx, lastIdx)
    }

    /**
     * Updates spans and paragraph styles cleanly when [newText] replaces [doc.text],
     * respecting UTF-16 surrogate boundaries for Malayalam/emojis and applying [typingFormat]
     * to newly inserted characters.
     */
    fun applyTextEdit(
        doc: RichDocument,
        newText: String,
        typingFormat: TypingFormat = TypingFormat(),
    ): RichDocument {
        val oldText = doc.text
        if (oldText == newText) return doc

        var prefix = 0
        val minLen = min(oldText.length, newText.length)
        while (prefix < minLen && oldText[prefix] == newText[prefix]) {
            prefix++
        }
        // Step back if we split a UTF-16 surrogate pair
        if (prefix > 0 && prefix < oldText.length && Character.isLowSurrogate(oldText[prefix])) {
            prefix--
        }

        var suffix = 0
        while (
            suffix < (oldText.length - prefix) &&
            suffix < (newText.length - prefix) &&
            oldText[oldText.length - 1 - suffix] == newText[newText.length - 1 - suffix]
        ) {
            suffix++
        }
        if (suffix > 0 &&
            (oldText.length - suffix) > 0 &&
            Character.isLowSurrogate(oldText[oldText.length - suffix])
        ) {
            suffix--
        }

        val oldEditEnd = oldText.length - suffix
        val newEditEnd = newText.length - suffix
        val delta = newText.length - oldText.length

        val updatedSpans = mutableListOf<RichSpan>()
        for (span in doc.spans) {
            when {
                span.end <= prefix -> updatedSpans.add(span)
                span.start >= oldEditEnd -> {
                    val ns = (span.start + delta).coerceIn(0, newText.length)
                    val ne = (span.end + delta).coerceIn(0, newText.length)
                    if (ne > ns) updatedSpans.add(span.copy(start = ns, end = ne))
                }
                else -> {
                    // Preserve portion strictly before edit
                    if (span.start < prefix) {
                        updatedSpans.add(span.copy(end = prefix))
                    }
                    // Preserve portion strictly after oldEditEnd
                    if (span.end > oldEditEnd) {
                        val afterStart = newEditEnd.coerceIn(0, newText.length)
                        val afterEnd = (span.end + delta).coerceIn(0, newText.length)
                        if (afterEnd > afterStart) {
                            updatedSpans.add(span.copy(start = afterStart, end = afterEnd))
                        }
                    }
                    // Pure insertion inside span when typing format isn't explicitly overriding
                    if (oldEditEnd == prefix && newEditEnd > prefix && !typingFormat.hasAnyStyle()) {
                        updatedSpans.add(span.copy(start = prefix, end = newEditEnd))
                    }
                }
            }
        }

        // Apply active typing format to inserted text
        if (newEditEnd > prefix && typingFormat.hasAnyStyle()) {
            updatedSpans.add(typingFormat.toSpan(prefix, newEditEnd))
        }

        // Remap paragraph styles when newlines are added or removed
        val oldNewlinesBeforeEdit = countNewlines(oldText, 0, prefix)
        val oldRemovedNewlines = countNewlines(oldText, prefix, oldEditEnd)
        val newInsertedNewlines = countNewlines(newText, prefix, newEditEnd)
        val pDelta = newInsertedNewlines - oldRemovedNewlines

        val updatedParagraphs = doc.paragraphs.mapNotNull { p ->
            when {
                p.paragraphIndex < oldNewlinesBeforeEdit -> p
                p.paragraphIndex == oldNewlinesBeforeEdit -> p
                p.paragraphIndex > oldNewlinesBeforeEdit + oldRemovedNewlines ->
                    p.copy(paragraphIndex = (p.paragraphIndex + pDelta).coerceAtLeast(0))
                else -> null
            }
        }

        return doc.copy(
            text = newText,
            spans = normalizeSpans(updatedSpans, newText.length),
            paragraphs = updatedParagraphs,
        )
    }

    fun toggleBold(doc: RichDocument, start: Int, end: Int): RichDocument =
        applySpanTransform(doc, start, end) { list ->
            val allOn = list.isNotEmpty() && list.all { it.bold }
            list.map { it.copy(bold = !allOn) }
        }

    fun toggleItalic(doc: RichDocument, start: Int, end: Int): RichDocument =
        applySpanTransform(doc, start, end) { list ->
            val allOn = list.isNotEmpty() && list.all { it.italic }
            list.map { it.copy(italic = !allOn) }
        }

    fun toggleUnderline(doc: RichDocument, start: Int, end: Int): RichDocument =
        applySpanTransform(doc, start, end) { list ->
            val allOn = list.isNotEmpty() && list.all { it.underline }
            list.map { it.copy(underline = !allOn) }
        }

    fun toggleStrikethrough(doc: RichDocument, start: Int, end: Int): RichDocument =
        applySpanTransform(doc, start, end) { list ->
            val allOn = list.isNotEmpty() && list.all { it.strikethrough }
            list.map { it.copy(strikethrough = !allOn) }
        }

    fun setSpanFontSize(doc: RichDocument, start: Int, end: Int, fontSizeSp: Int?): RichDocument =
        applySpanTransform(doc, start, end) { list ->
            list.map { it.copy(fontSizeSp = fontSizeSp) }
        }

    fun setSpanTextColor(doc: RichDocument, start: Int, end: Int, colorArgb: Int?): RichDocument =
        applySpanTransform(doc, start, end) { list ->
            list.map { it.copy(textColorArgb = colorArgb) }
        }

    fun setSpanHighlightColor(doc: RichDocument, start: Int, end: Int, colorArgb: Int?): RichDocument =
        applySpanTransform(doc, start, end) { list ->
            list.map { it.copy(highlightColorArgb = colorArgb) }
        }

    fun clearFormatting(doc: RichDocument, start: Int, end: Int): RichDocument {
        val lo = min(start, end).coerceIn(0, doc.text.length)
        val hi = max(start, end).coerceIn(0, doc.text.length)
        val pRange = paragraphIndicesForSelection(doc.text, lo, hi)
        val cleanedParagraphs = doc.paragraphs.filterNot { it.paragraphIndex in pRange }
        val cleanedSpans = if (hi > lo) {
            applySpanTransform(doc, lo, hi) { emptyList() }.spans
        } else {
            doc.spans
        }
        return doc.copy(spans = cleanedSpans, paragraphs = cleanedParagraphs)
    }

    fun setHeadingForSelection(doc: RichDocument, start: Int, end: Int, heading: RichHeading): RichDocument =
        updateParagraphStyles(doc, start, end) { it.copy(heading = heading) }

    fun setAlignmentForSelection(doc: RichDocument, start: Int, end: Int, alignment: RichAlignment): RichDocument =
        updateParagraphStyles(doc, start, end) { it.copy(alignment = alignment) }

    fun adjustIndentForSelection(doc: RichDocument, start: Int, end: Int, delta: Int): RichDocument =
        updateParagraphStyles(doc, start, end) {
            it.copy(indentLevel = (it.indentLevel + delta).coerceIn(0, 6))
        }

    /**
     * Toggles bullet prefixes ("• ") on the selected paragraph lines while keeping spans aligned.
     */
    fun toggleBulletList(doc: RichDocument, selStart: Int, selEnd: Int): Pair<RichDocument, IntRange> =
        transformSelectedParagraphLines(doc, selStart, selEnd, targetType = RichListType.BULLET)

    fun toggleNumberedList(doc: RichDocument, selStart: Int, selEnd: Int): Pair<RichDocument, IntRange> =
        transformSelectedParagraphLines(doc, selStart, selEnd, targetType = RichListType.NUMBERED)

    private fun transformSelectedParagraphLines(
        doc: RichDocument,
        selStart: Int,
        selEnd: Int,
        targetType: RichListType,
    ): Pair<RichDocument, IntRange> {
        val ranges = paragraphRanges(doc.text)
        val pIndices = paragraphIndicesForSelection(doc.text, selStart, selEnd)
        val bulletRegex = Regex("^•\\s+")
        val numberRegex = Regex("^\\d+\\.\\s+")

        val selectedLines = pIndices.map { idx ->
            val r = ranges[idx]
            doc.text.substring(r.first, r.last + 1)
        }
        val alreadyTarget = when (targetType) {
            RichListType.BULLET -> selectedLines.all { bulletRegex.containsMatchIn(it) }
            RichListType.NUMBERED -> selectedLines.all { numberRegex.containsMatchIn(it) }
            RichListType.NONE -> true
        }

        var working = doc
        var cursorPos = max(selStart, selEnd)
        val sb = StringBuilder()
        var numberCounter = 1
        for (idx in ranges.indices) {
            val r = ranges[idx]
            val line = doc.text.substring(r.first, r.last + 1)
            val newLine = if (idx in pIndices) {
                val stripped = line.replaceFirst(bulletRegex, "").replaceFirst(numberRegex, "")
                if (alreadyTarget) {
                    stripped
                } else if (targetType == RichListType.BULLET) {
                    "• $stripped"
                } else {
                    "${numberCounter++}. $stripped"
                }
            } else {
                line
            }
            sb.append(newLine)
            if (idx < ranges.lastIndex) sb.append('\n')
            if (idx == pIndices.last) {
                cursorPos = sb.length
            }
        }
        working = applyTextEdit(working, sb.toString())
        val finalType = if (alreadyTarget) RichListType.NONE else targetType
        working = updateParagraphStyles(working, cursorPos, cursorPos) {
            it.copy(listType = finalType)
        }
        return working to (cursorPos..cursorPos)
    }

    fun resolveTypingFormatAtCursor(doc: RichDocument, cursor: Int): TypingFormat {
        val probe = (cursor - 1).coerceAtLeast(0)
        val active = doc.spans.firstOrNull { probe >= it.start && probe < it.end } ?: return TypingFormat()
        return TypingFormat(
            bold = active.bold,
            italic = active.italic,
            underline = active.underline,
            strikethrough = active.strikethrough,
            fontSizeSp = active.fontSizeSp,
            textColorArgb = active.textColorArgb,
            highlightColorArgb = active.highlightColorArgb,
        )
    }

    fun styleForParagraph(doc: RichDocument, paragraphIndex: Int): RichParagraphStyle =
        doc.paragraphs.firstOrNull { it.paragraphIndex == paragraphIndex }
            ?: RichParagraphStyle(paragraphIndex)

    fun toAnnotatedString(
        doc: RichDocument,
        defaultTextColor: Color,
    ): AnnotatedString {
        return buildAnnotatedString {
            append(doc.text)
            val baseFontFamily = when (doc.defaultFontFamily) {
                RichFontFamily.SANS_SERIF -> FontFamily.SansSerif
                RichFontFamily.SERIF -> FontFamily.Serif
                RichFontFamily.MONOSPACE -> FontFamily.Monospace
            }

            // 1. Default base font style over full text
            if (doc.text.isNotEmpty()) {
                addStyle(
                    SpanStyle(
                        fontFamily = baseFontFamily,
                        fontSize = doc.defaultFontSizeSp.sp,
                        color = defaultTextColor,
                    ),
                    start = 0,
                    end = doc.text.length,
                )
            }

            // 2. Paragraph styles & Heading styles
            val ranges = paragraphRanges(doc.text)
            ranges.forEachIndexed { idx, range ->
                val pStyle = styleForParagraph(doc, idx)
                val align = when (pStyle.alignment) {
                    RichAlignment.LEFT -> TextAlign.Start
                    RichAlignment.CENTER -> TextAlign.Center
                    RichAlignment.RIGHT -> TextAlign.End
                    RichAlignment.JUSTIFY -> TextAlign.Justify
                }
                val indentSp = (pStyle.indentLevel * 18).sp
                val baseFontSize = if (pStyle.heading != RichHeading.PARAGRAPH) {
                    pStyle.heading.scaleSp
                } else {
                    doc.defaultFontSizeSp
                }
                val spacingMult = pStyle.lineSpacingMultiplier ?: doc.defaultLineSpacing
                val lineHeightSp = (baseFontSize * spacingMult).sp

                val pEnd = if (idx < ranges.lastIndex) range.last + 2 else doc.text.length
                val pStart = range.first.coerceIn(0, doc.text.length)
                val pEndClamped = pEnd.coerceIn(pStart, doc.text.length)
                if (pEndClamped > pStart || doc.text.isEmpty()) {
                    addStyle(
                        ParagraphStyle(
                            textAlign = align,
                            textIndent = TextIndent(firstLine = indentSp, restLine = indentSp),
                            lineHeight = lineHeightSp,
                        ),
                        start = pStart,
                        end = pEndClamped,
                    )
                }

                // Heading base span across paragraph characters
                if (pStyle.heading != RichHeading.PARAGRAPH && range.last >= range.first) {
                    addStyle(
                        SpanStyle(
                            fontSize = pStyle.heading.scaleSp.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = baseFontFamily,
                        ),
                        start = range.first,
                        end = range.last + 1,
                    )
                }
            }

            // 3. Per-range inline rich spans (highest precedence)
            doc.spans.forEach { span ->
                val s = span.start.coerceIn(0, doc.text.length)
                val e = span.end.coerceIn(s, doc.text.length)
                if (e > s) {
                    val decoration = when {
                        span.underline && span.strikethrough -> TextDecoration.combine(
                            listOf(TextDecoration.Underline, TextDecoration.LineThrough),
                        )
                        span.underline -> TextDecoration.Underline
                        span.strikethrough -> TextDecoration.LineThrough
                        else -> TextDecoration.None
                    }
                    addStyle(
                        SpanStyle(
                            fontWeight = if (span.bold) FontWeight.Bold else null,
                            fontStyle = if (span.italic) FontStyle.Italic else null,
                            textDecoration = if (decoration != TextDecoration.None) decoration else null,
                            fontSize = span.fontSizeSp?.sp ?: androidx.compose.ui.unit.TextUnit.Unspecified,
                            color = span.textColorArgb?.let { Color(it) } ?: Color.Unspecified,
                            background = span.highlightColorArgb?.let { Color(it) } ?: Color.Unspecified,
                        ),
                        start = s,
                        end = e,
                    )
                }
            }
        }
    }

    private fun updateParagraphStyles(
        doc: RichDocument,
        selStart: Int,
        selEnd: Int,
        updater: (RichParagraphStyle) -> RichParagraphStyle,
    ): RichDocument {
        val targetIndices = paragraphIndicesForSelection(doc.text, selStart, selEnd)
        val byIndex = doc.paragraphs.associateBy { it.paragraphIndex }.toMutableMap()
        for (idx in targetIndices) {
            val current = byIndex[idx] ?: RichParagraphStyle(idx)
            val next = updater(current)
            if (next.isDefault()) {
                byIndex.remove(idx)
            } else {
                byIndex[idx] = next
            }
        }
        return doc.copy(paragraphs = byIndex.values.sortedBy { it.paragraphIndex })
    }

    private fun applySpanTransform(
        doc: RichDocument,
        selStart: Int,
        selEnd: Int,
        transform: (List<RichSpan>) -> List<RichSpan>,
    ): RichDocument {
        val lo = min(selStart, selEnd).coerceIn(0, doc.text.length)
        val hi = max(selStart, selEnd).coerceIn(0, doc.text.length)
        if (hi <= lo) return doc

        val outside = mutableListOf<RichSpan>()
        val boundaries = sortedSetOf(lo, hi)

        for (s in doc.spans) {
            if (s.end <= lo || s.start >= hi) {
                outside.add(s)
            } else {
                if (s.start < lo) outside.add(s.copy(end = lo))
                if (s.end > hi) outside.add(s.copy(start = hi))
                boundaries.add(max(lo, s.start))
                boundaries.add(min(hi, s.end))
            }
        }

        val sortedPoints = boundaries.toList()
        val segments = mutableListOf<RichSpan>()
        for (i in 0 until sortedPoints.lastIndex) {
            val a = sortedPoints[i]
            val b = sortedPoints[i + 1]
            if (b > a) {
                val base = doc.spans.firstOrNull { it.start <= a && it.end >= b }
                    ?.copy(start = a, end = b)
                    ?: RichSpan(start = a, end = b)
                segments.add(base)
            }
        }

        val transformed = transform(segments)
        return doc.copy(spans = normalizeSpans(outside + transformed, doc.text.length))
    }

    internal fun normalizeSpans(rawSpans: List<RichSpan>, maxLen: Int): List<RichSpan> {
        val clean = rawSpans
            .mapNotNull { s ->
                val start = s.start.coerceIn(0, maxLen)
                val end = s.end.coerceIn(0, maxLen)
                if (end > start && s.hasAnyStyle()) s.copy(start = start, end = end) else null
            }
            .sortedWith(compareBy<RichSpan> { it.start }.thenBy { it.end })

        if (clean.isEmpty()) return emptyList()
        val merged = mutableListOf<RichSpan>()
        for (item in clean) {
            val prev = merged.lastOrNull()
            if (prev != null && prev.end == item.start && prev.sameStyleAs(item)) {
                merged[merged.lastIndex] = prev.copy(end = item.end)
            } else {
                merged.add(item)
            }
        }
        return merged
    }

    private fun countNewlines(s: String, from: Int, to: Int): Int {
        var count = 0
        val safeFrom = from.coerceIn(0, s.length)
        val safeTo = to.coerceIn(safeFrom, s.length)
        for (i in safeFrom until safeTo) {
            if (s[i] == '\n') count++
        }
        return count
    }
}
