package com.example.feature.text

import java.text.BreakIterator
import java.text.Collator
import java.util.Locale

data class TextMetrics(
    val words: Int,
    val characters: Int,
    val charactersNoSpaces: Int,
    val sentences: Int,
    val lines: Int,
)

object TextProcessor {

    /**
     * Uses ICU BreakIterator grapheme clusters so Malayalam ligatures, chillu letters,
     * vowel signs, and multi-codepoint emojis are never split or miscounted.
     */
    fun analyze(text: String): TextMetrics {
        if (text.isEmpty()) {
            return TextMetrics(words = 0, characters = 0, charactersNoSpaces = 0, sentences = 0, lines = 0)
        }
        val charCount = countGraphemes(text)
        val noSpaceCount = countGraphemes(text.filterNot { it.isWhitespace() })
        val words = text.trim().split(Regex("\\s+")).count { it.isNotEmpty() }
        val lines = text.split('\n').size

        val sentenceIter = BreakIterator.getSentenceInstance(Locale.getDefault())
        sentenceIter.setText(text)
        var sentences = 0
        var start = sentenceIter.first()
        var end = sentenceIter.next()
        while (end != BreakIterator.DONE) {
            if (text.substring(start, end).any { !it.isWhitespace() }) {
                sentences++
            }
            start = end
            end = sentenceIter.next()
        }

        return TextMetrics(
            words = words,
            characters = charCount,
            charactersNoSpaces = noSpaceCount,
            sentences = sentences,
            lines = lines,
        )
    }

    private fun countGraphemes(text: String): Int {
        if (text.isEmpty()) return 0
        val iter = BreakIterator.getCharacterInstance(Locale.getDefault())
        iter.setText(text)
        var count = 0
        while (iter.next() != BreakIterator.DONE) {
            count++
        }
        return count
    }

    fun toUpperCase(text: String): String = text.uppercase(Locale.getDefault())

    fun toLowerCase(text: String): String = text.lowercase(Locale.getDefault())

    /**
     * Word-boundary Title Case that preserves Unicode/Malayalam/emoji tokens cleanly.
     */
    fun toTitleCase(text: String): String {
        if (text.isEmpty()) return text
        val result = StringBuilder(text.length)
        var capitalizeNext = true
        val iter = BreakIterator.getCharacterInstance(Locale.getDefault())
        iter.setText(text)
        var start = iter.first()
        var end = iter.next()
        while (end != BreakIterator.DONE) {
            val grapheme = text.substring(start, end)
            val firstCp = grapheme.codePointAt(0)
            if (Character.isWhitespace(firstCp)) {
                result.append(grapheme)
                capitalizeNext = true
            } else if (capitalizeNext) {
                result.append(grapheme.uppercase(Locale.getDefault()))
                capitalizeNext = false
            } else {
                result.append(grapheme.lowercase(Locale.getDefault()))
            }
            start = end
            end = iter.next()
        }
        return result.toString()
    }

    fun removeExtraSpaces(text: String): String {
        return text.lines()
            .joinToString("\n") { line ->
                line.trim().replace(Regex("[ \\t]+"), " ")
            }
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
    }

    fun removeDuplicateLines(text: String): String {
        val seen = LinkedHashSet<String>()
        text.lines().forEach { seen.add(it) }
        return seen.joinToString("\n")
    }

    fun sortLinesAlphabetically(text: String): String {
        val collator = Collator.getInstance(Locale.getDefault()).apply {
            strength = Collator.PRIMARY
        }
        return text.lines()
            .sortedWith(collator)
            .joinToString("\n")
    }

    fun findAndReplace(text: String, find: String, replace: String, ignoreCase: Boolean = false): Pair<String, Int> {
        if (find.isEmpty()) return text to 0
        var count = 0
        var index = 0
        val out = StringBuilder()
        while (true) {
            val match = text.indexOf(find, startIndex = index, ignoreCase = ignoreCase)
            if (match < 0) {
                out.append(text.substring(index))
                break
            }
            out.append(text.substring(index, match))
            out.append(replace)
            count++
            index = match + find.length
        }
        return out.toString() to count
    }
}
