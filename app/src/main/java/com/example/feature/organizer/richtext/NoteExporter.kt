package com.example.feature.organizer.richtext

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.AbsoluteSizeSpan
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.text.style.StrikethroughSpan
import android.text.style.StyleSpan
import android.text.style.TypefaceSpan
import android.text.style.UnderlineSpan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

object NoteExporter {

    /**
     * Pure-Kotlin TXT export helper (unit testable on JVM without Android context).
     */
    fun buildPlainTextExport(title: String, folder: String, doc: RichDocument): String = buildString {
        val cleanTitle = title.trim().ifEmpty { "Untitled Note" }
        append(cleanTitle).append('\n')
        append("Folder: ").append(folder).append('\n')
        append("=".repeat(min(40, cleanTitle.length.coerceAtLeast(12)))).append("\n\n")
        append(doc.text)
    }

    /**
     * Pure-Kotlin HTML export preserving spans, headings, alignment, indentation, colors, highlights,
     * and full UTF-8 Unicode (Malayalam, emojis, etc.).
     */
    fun buildHtmlExport(
        title: String,
        folder: String,
        doc: RichDocument,
        updatedAtMillis: Long? = null,
    ): String {
        val cleanTitle = title.trim().ifEmpty { "Untitled Note" }
        val ranges = RichTextEngine.paragraphRanges(doc.text)
        val bodyHtml = buildString {
            ranges.forEachIndexed { pIdx, pRange ->
                val pStyle = RichTextEngine.styleForParagraph(doc, pIdx)
                val tag = when (pStyle.heading) {
                    RichHeading.H1 -> "h1"
                    RichHeading.H2 -> "h2"
                    RichHeading.H3 -> "h3"
                    RichHeading.PARAGRAPH -> "p"
                }
                val cssParts = mutableListOf<String>()
                when (pStyle.alignment) {
                    RichAlignment.LEFT -> Unit
                    RichAlignment.CENTER -> cssParts.add("text-align:center")
                    RichAlignment.RIGHT -> cssParts.add("text-align:right")
                    RichAlignment.JUSTIFY -> cssParts.add("text-align:justify")
                }
                if (pStyle.indentLevel > 0) {
                    cssParts.add("margin-left:${pStyle.indentLevel * 24}px")
                }
                val ls = pStyle.lineSpacingMultiplier ?: doc.defaultLineSpacing
                cssParts.add(String.format(Locale.US, "line-height:%.2f", ls))

                val styleAttr = if (cssParts.isNotEmpty()) " style=\"${cssParts.joinToString(";")}\"" else ""
                append("<$tag$styleAttr>")
                if (pRange.last < pRange.first) {
                    append("<br/>")
                } else {
                    appendParagraphSpansHtml(doc, pRange.first, pRange.last + 1, this)
                }
                append("</$tag>\n")
            }
        }

        val metaLine = buildString {
            append("Folder: ").append(escapeHtml(folder))
            if (updatedAtMillis != null) {
                val formatted = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                    .format(Date(updatedAtMillis))
                append(" &bull; Updated: ").append(escapeHtml(formatted))
            }
        }

        return """
            <!DOCTYPE html>
            <html lang="en">
            <head>
              <meta charset="UTF-8" />
              <meta name="viewport" content="width=device-width, initial-scale=1.0" />
              <title>${escapeHtml(cleanTitle)}</title>
              <style>
                body {
                  font-family: ${doc.defaultFontFamily.cssFamily};
                  font-size: ${doc.defaultFontSizeSp}px;
                  line-height: ${String.format(Locale.US, "%.2f", doc.defaultLineSpacing)};
                  color: #111827;
                  max-width: 780px;
                  margin: 32px auto;
                  padding: 0 20px;
                  word-wrap: break-word;
                }
                .note-title { font-size: 28px; margin-bottom: 4px; color: #0F172A; }
                .note-meta { font-size: 13px; color: #64748B; margin-bottom: 24px; padding-bottom: 12px; border-bottom: 1px solid #E2E8F0; }
                h1 { font-size: 26px; margin: 16px 0 8px; }
                h2 { font-size: 22px; margin: 14px 0 6px; }
                h3 { font-size: 19px; margin: 12px 0 6px; }
                p { margin: 8px 0; white-space: pre-wrap; }
              </style>
            </head>
            <body>
              <div class="note-title">${escapeHtml(cleanTitle)}</div>
              <div class="note-meta">$metaLine</div>
              $bodyHtml
            </body>
            </html>
        """.trimIndent()
    }

    private fun appendParagraphSpansHtml(
        doc: RichDocument,
        pStart: Int,
        pEnd: Int,
        out: StringBuilder,
    ) {
        val points = sortedSetOf(pStart, pEnd)
        doc.spans.forEach { sp ->
            if (sp.end > pStart && sp.start < pEnd) {
                points.add(max(pStart, sp.start))
                points.add(min(pEnd, sp.end))
            }
        }
        val pts = points.toList()
        for (i in 0 until pts.lastIndex) {
            val a = pts[i]
            val b = pts[i + 1]
            if (b <= a) continue
            val chunk = escapeHtml(doc.text.substring(a, b))
            val active = doc.spans.firstOrNull { it.start <= a && it.end >= b }
            if (active == null || !active.hasAnyStyle()) {
                out.append(chunk)
            } else {
                val styles = mutableListOf<String>()
                if (active.bold) styles.add("font-weight:bold")
                if (active.italic) styles.add("font-style:italic")
                val decos = mutableListOf<String>()
                if (active.underline) decos.add("underline")
                if (active.strikethrough) decos.add("line-through")
                if (decos.isNotEmpty()) styles.add("text-decoration:${decos.joinToString(" ")}")
                active.fontSizeSp?.let { styles.add("font-size:${it}px") }
                active.textColorArgb?.let { styles.add(String.format(Locale.US, "color:#%06X", it and 0xFFFFFF)) }
                active.highlightColorArgb?.let {
                    styles.add(String.format(Locale.US, "background-color:#%06X;padding:1px 2px;border-radius:3px", it and 0xFFFFFF))
                }
                out.append("<span style=\"").append(styles.joinToString(";")).append("\">")
                out.append(chunk)
                out.append("</span>")
            }
        }
    }

    private fun escapeHtml(raw: String): String = buildString(raw.length + 16) {
        for (ch in raw) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&#39;")
                else -> append(ch)
            }
        }
    }

    suspend fun exportTxtToUri(
        context: Context,
        targetUri: Uri,
        title: String,
        folder: String,
        doc: RichDocument,
    ): Long = withContext(Dispatchers.IO) {
        val bytes = buildPlainTextExport(title, folder, doc).toByteArray(Charsets.UTF_8)
        context.contentResolver.openOutputStream(targetUri)?.use { out ->
            out.write(bytes)
        } ?: error("Unable to open output stream")
        bytes.size.toLong()
    }

    suspend fun exportHtmlToUri(
        context: Context,
        targetUri: Uri,
        title: String,
        folder: String,
        doc: RichDocument,
        updatedAtMillis: Long,
    ): Long = withContext(Dispatchers.IO) {
        val bytes = buildHtmlExport(title, folder, doc, updatedAtMillis).toByteArray(Charsets.UTF_8)
        context.contentResolver.openOutputStream(targetUri)?.use { out ->
            out.write(bytes)
        } ?: error("Unable to open output stream")
        bytes.size.toLong()
    }

    /**
     * Generates a true A4 multi-page PDF via Android PdfDocument + StaticLayout so complex scripts
     * (Malayalam, Unicode, emojis), headings, alignment, indentation, colors, and highlights
     * render reliably without missing-glyph font crashes.
     */
    suspend fun buildPdfFile(
        context: Context,
        title: String,
        folder: String,
        doc: RichDocument,
        updatedAtMillis: Long,
    ): File = withContext(Dispatchers.IO) {
        val outFile = File.createTempFile("omnikit_note_", ".pdf", context.cacheDir)
        val pageWidth = 595 // A4 at 72pt
        val pageHeight = 842
        val marginH = 44f
        val marginTop = 48f
        val marginBottom = 48f
        val contentWidth = (pageWidth - marginH * 2).toInt()

        val baseTypeface = when (doc.defaultFontFamily) {
            RichFontFamily.SANS_SERIF -> Typeface.SANS_SERIF
            RichFontFamily.SERIF -> Typeface.SERIF
            RichFontFamily.MONOSPACE -> Typeface.MONOSPACE
        }

        val pdf = PdfDocument()
        try {
            var pageNumber = 1
            var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
            var canvas: Canvas = page.canvas
            var cursorY = marginTop

            fun startNewPage() {
                drawPageFooter(canvas, pageWidth, pageHeight, pageNumber)
                pdf.finishPage(page)
                pageNumber++
                page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
                canvas = page.canvas
                cursorY = marginTop
            }

            // Title & Meta header on first page
            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(15, 23, 42)
                textSize = 20f
                typeface = Typeface.create(baseTypeface, Typeface.BOLD)
            }
            val cleanTitle = title.trim().ifEmpty { "Untitled Note" }
            val titleLayout = StaticLayout.Builder
                .obtain(cleanTitle, 0, cleanTitle.length, titlePaint, contentWidth)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(0f, 1.15f)
                .build()
            canvas.save()
            canvas.translate(marginH, cursorY)
            titleLayout.draw(canvas)
            canvas.restore()
            cursorY += titleLayout.height + 6f

            val metaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(100, 116, 139)
                textSize = 10f
                typeface = baseTypeface
            }
            val formattedDate = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                .format(Date(updatedAtMillis))
            val metaText = "$folder  •  Updated $formattedDate"
            canvas.drawText(metaText, marginH, cursorY + 10f, metaPaint)
            cursorY += 18f

            val dividerPaint = Paint().apply {
                color = Color.rgb(203, 213, 225)
                strokeWidth = 1f
            }
            canvas.drawLine(marginH, cursorY, pageWidth - marginH, cursorY, dividerPaint)
            cursorY += 14f

            val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(17, 24, 39)
                textSize = doc.defaultFontSizeSp.toFloat() * 0.85f
                typeface = baseTypeface
            }

            val pRanges = RichTextEngine.paragraphRanges(doc.text)
            for ((pIdx, pRange) in pRanges.withIndex()) {
                val pStyle = RichTextEngine.styleForParagraph(doc, pIdx)
                val indentPx = (pStyle.indentLevel * 18f)
                val availW = max(120, (contentWidth - indentPx).toInt())

                if (pRange.last < pRange.first) {
                    val blankAdvance = bodyPaint.textSize * 0.9f
                    if (cursorY + blankAdvance > pageHeight - marginBottom) {
                        startNewPage()
                    }
                    cursorY += blankAdvance
                    continue
                }

                val pText = doc.text.substring(pRange.first, pRange.last + 1)
                val ssb = SpannableStringBuilder(pText)

                // Heading base styling
                if (pStyle.heading != RichHeading.PARAGRAPH) {
                    val headingPt = (pStyle.heading.scaleSp * 0.85f).toInt()
                    ssb.setSpan(AbsoluteSizeSpan(headingPt, true), 0, pText.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    ssb.setSpan(StyleSpan(Typeface.BOLD), 0, pText.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }

                // Inline spans within paragraph
                doc.spans.forEach { sp ->
                    val overlapStart = max(pRange.first, sp.start)
                    val overlapEnd = min(pRange.last + 1, sp.end)
                    if (overlapEnd > overlapStart) {
                        val ls = overlapStart - pRange.first
                        val le = overlapEnd - pRange.first
                        if (sp.bold && sp.italic) {
                            ssb.setSpan(StyleSpan(Typeface.BOLD_ITALIC), ls, le, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                        } else if (sp.bold) {
                            ssb.setSpan(StyleSpan(Typeface.BOLD), ls, le, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                        } else if (sp.italic) {
                            ssb.setSpan(StyleSpan(Typeface.ITALIC), ls, le, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                        }
                        if (sp.underline) {
                            ssb.setSpan(UnderlineSpan(), ls, le, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                        }
                        if (sp.strikethrough) {
                            ssb.setSpan(StrikethroughSpan(), ls, le, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                        }
                        sp.fontSizeSp?.let { fs ->
                            ssb.setSpan(AbsoluteSizeSpan((fs * 0.85f).toInt(), true), ls, le, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                        }
                        sp.textColorArgb?.let { c ->
                            ssb.setSpan(ForegroundColorSpan(c), ls, le, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                        }
                        sp.highlightColorArgb?.let { hc ->
                            ssb.setSpan(BackgroundColorSpan(hc), ls, le, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                        }
                        ssb.setSpan(
                            TypefaceSpan(
                                when (doc.defaultFontFamily) {
                                    RichFontFamily.SANS_SERIF -> "sans-serif"
                                    RichFontFamily.SERIF -> "serif"
                                    RichFontFamily.MONOSPACE -> "monospace"
                                },
                            ),
                            ls,
                            le,
                            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
                        )
                    }
                }

                val align = when (pStyle.alignment) {
                    RichAlignment.CENTER -> Layout.Alignment.ALIGN_CENTER
                    RichAlignment.RIGHT -> Layout.Alignment.ALIGN_OPPOSITE
                    RichAlignment.LEFT, RichAlignment.JUSTIFY -> Layout.Alignment.ALIGN_NORMAL
                }
                val lsMult = pStyle.lineSpacingMultiplier ?: doc.defaultLineSpacing
                val layout = StaticLayout.Builder
                    .obtain(ssb, 0, ssb.length, bodyPaint, availW)
                    .setAlignment(align)
                    .setLineSpacing(0f, lsMult)
                    .setIncludePad(true)
                    .build()

                // Draw line-by-line so long paragraphs paginate cleanly without clipping
                for (lineIdx in 0 until layout.lineCount) {
                    val lineTop = layout.getLineTop(lineIdx)
                    val lineBottom = layout.getLineBottom(lineIdx)
                    val lineHeight = (lineBottom - lineTop).toFloat()
                    if (cursorY + lineHeight > pageHeight - marginBottom) {
                        startNewPage()
                    }
                    canvas.save()
                    canvas.translate(marginH + indentPx, cursorY - lineTop)
                    canvas.clipRect(0, lineTop, availW, lineBottom)
                    layout.draw(canvas)
                    canvas.restore()
                    cursorY += lineHeight
                }
                cursorY += 4f
            }

            drawPageFooter(canvas, pageWidth, pageHeight, pageNumber)
            pdf.finishPage(page)

            FileOutputStream(outFile).use { out ->
                pdf.writeTo(out)
            }
        } finally {
            pdf.close()
        }
        outFile
    }

    suspend fun exportPdfToUri(
        context: Context,
        targetUri: Uri,
        title: String,
        folder: String,
        doc: RichDocument,
        updatedAtMillis: Long,
    ): Long = withContext(Dispatchers.IO) {
        val pdfFile = buildPdfFile(context, title, folder, doc, updatedAtMillis)
        try {
            context.contentResolver.openOutputStream(targetUri)?.use { out ->
                pdfFile.inputStream().use { input -> input.copyTo(out, 16 * 1024) }
            } ?: error("Unable to open PDF export location")
            pdfFile.length()
        } finally {
            pdfFile.delete()
        }
    }

    private fun drawPageFooter(canvas: Canvas, pageWidth: Int, pageHeight: Int, pageNumber: Int) {
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(148, 163, 184)
            textSize = 9f
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText("OMNIKIT Notes • Page $pageNumber", pageWidth - 44f, pageHeight - 22f, footerPaint)
    }
}
