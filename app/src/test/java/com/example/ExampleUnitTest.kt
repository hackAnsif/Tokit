package com.example

import com.example.core.catalog.ToolCatalog
import com.example.core.data.repository.OutputFolderOption
import com.example.core.model.ThemeMode
import com.example.core.ui.components.formatReadableBytes
import com.example.feature.calculator.AngleMode
import com.example.feature.calculator.CalculatorEngine
import com.example.feature.calculator.ConverterCategory
import com.example.feature.files.FileManagerProcessor
import com.example.feature.files.ViewerKind
import com.example.feature.files.resolveViewerKind
import com.example.feature.organizer.richtext.NoteExporter
import com.example.feature.organizer.richtext.RichAlignment
import com.example.feature.organizer.richtext.RichDocument
import com.example.feature.organizer.richtext.RichDocumentCodec
import com.example.feature.organizer.richtext.RichFontFamily
import com.example.feature.organizer.richtext.RichHeading
import com.example.feature.organizer.richtext.RichTextEngine
import com.example.feature.organizer.richtext.TypingFormat
import com.example.feature.pdf.PdfProcessor
import com.example.feature.qr.QrProcessor
import com.example.feature.signature.SignatureJsonCodec
import com.example.feature.signature.SignaturePoint
import com.example.feature.signature.SignatureStroke
import com.example.feature.text.TextProcessor
import com.example.feature.zip.ZipProcessor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.math.PI

class ExampleUnitTest {

    @Test
    fun catalog_hasNineCategories_andValidToolLinks() {
        assertEquals(9, ToolCatalog.categories.size)
        assertEquals(36, ToolCatalog.tools.size)
        ToolCatalog.tools.forEach { tool ->
            val category = ToolCatalog.categoryById(tool.categoryId)
            assertEquals(tool.categoryId, category.id)
        }
    }

    @Test
    fun localSearch_matchesPromptExampleAndNewFeatureQueries() {
        val queries = listOf(
            "Compress PDF" to "pdf_compress",
            "Make image 100 KB" to "img_target_kb",
            "Convert PNG to JPG" to "img_png_to_jpg",
            "Merge PDF" to "pdf_merge",
            "Create QR" to "qr_create",
            "Extract ZIP" to "zip_extract",
            "Scan document" to "scan_document",
            "Signature Maker" to "signature_maker",
            "Scientific calculator" to "calc_scientific",
            "Shopping list" to "shopping_lists",
            "To-Do" to "todo_lists",
            "Reminder" to "offline_reminders",
        )
        queries.forEach { (query, expectedToolId) ->
            val results = ToolCatalog.searchTools(query)
            assertTrue("Expected non-empty results for '$query'", results.isNotEmpty())
            assertEquals("Expected '$expectedToolId' first for '$query'", expectedToolId, results.first().id)
        }
    }

    @Test
    fun pdfPageRangeParser_handlesRangesDuplicatesAndInvalidBounds() {
        assertEquals(listOf(0, 2, 4, 5, 6), PdfProcessor.parsePageRanges("1, 3, 5-7, 3, 99", totalPages = 10))
        assertEquals(listOf(2, 3, 4), PdfProcessor.parsePageRanges("5-3", totalPages = 10))
        assertEquals(emptyList<Int>(), PdfProcessor.parsePageRanges("abc", totalPages = 5))
        assertEquals(emptyList<Int>(), PdfProcessor.parsePageRanges("", totalPages = 5))
    }

    @Test
    fun zipPathSanitizer_blocksZipSlipAndPathTraversal() {
        assertNull(ZipProcessor.sanitizeZipEntryPath("../../etc/passwd"))
        assertNull(ZipProcessor.sanitizeZipEntryPath("..\\..\\windows\\system32\\cmd.exe"))
        assertNull(ZipProcessor.sanitizeZipEntryPath("docs/../../secret.txt"))
        assertNull(ZipProcessor.sanitizeZipEntryPath("C:\\evil.txt"))
        assertEquals("folder/report.pdf", ZipProcessor.sanitizeZipEntryPath("/folder/report.pdf"))
        assertEquals("notes.txt", ZipProcessor.sanitizeZipEntryPath("./notes.txt"))
    }

    @Test
    fun qrPayloadParser_classifiesStructuredPayloadsSafely() {
        val urlInfo = QrProcessor.parseDecodedPayload("https://example.org/docs")
        assertEquals("Website URL", urlInfo.detectedKind)
        assertTrue(urlInfo.isWebUrl)
        assertEquals("Domain" to "example.org", urlInfo.safeDetails.first())

        val wifiInfo = QrProcessor.parseDecodedPayload("WIFI:T:WPA;S:OfficeNet;P:s3cr3t;;")
        assertEquals("Wi-Fi Network", wifiInfo.detectedKind)
        assertFalse(wifiInfo.isWebUrl)
        assertTrue(wifiInfo.safeDetails.contains("Network (SSID)" to "OfficeNet"))
        assertTrue(wifiInfo.safeDetails.contains("Security" to "WPA"))

        val vcardInfo = QrProcessor.parseDecodedPayload("BEGIN:VCARD\nVERSION:3.0\nFN:Asha Nair\nTEL:+919000000000\nEND:VCARD")
        assertEquals("Contact (vCard)", vcardInfo.detectedKind)
        assertFalse(vcardInfo.isWebUrl)
        assertTrue(vcardInfo.safeDetails.contains("Name" to "Asha Nair"))

        val emailInfo = QrProcessor.parseDecodedPayload("mailto:hello@omnikit.local?subject=Hi")
        assertEquals("Email", emailInfo.detectedKind)
        assertEquals("Address" to "hello@omnikit.local", emailInfo.safeDetails.first())

        val textInfo = QrProcessor.parseDecodedPayload("Hello Offline")
        assertEquals("Plain Text", textInfo.detectedKind)
        assertFalse(textInfo.isWebUrl)
    }

    @Test
    fun textProcessor_preservesMalayalamAndEmojiWithoutCorruption() {
        val malayalam = "മലയാളം ടെസ്റ്റ് 👍🏽"
        val stats = TextProcessor.analyze(malayalam)
        assertEquals(3, stats.words)
        assertTrue(stats.characters > 0)
        assertEquals(1, stats.lines)

        // Multi-codepoint ZWJ family emoji counts as 1 grapheme cluster
        assertEquals(1, TextProcessor.analyze("👨‍👩‍👧‍👦").characters)

        assertTrue(TextProcessor.removeExtraSpaces("  മലയാളം   ടെസ്റ്റ്  ").contains("മലയാളം ടെസ്റ്റ്"))
        assertEquals("മലയാളം\nടെസ്റ്റ്", TextProcessor.removeDuplicateLines("മലയാളം\nമലയാളം\nടെസ്റ്റ്"))
        assertEquals("Hello World", TextProcessor.toTitleCase("hello WORLD"))
        assertEquals("alpha\nbeta\ngamma", TextProcessor.sortLinesAlphabetically("gamma\nalpha\nbeta"))

        val (replaced, count) = TextProcessor.findAndReplace("Hello world hello", "hello", "Hi", ignoreCase = true)
        assertEquals(2, count)
        assertEquals("Hi world Hi", replaced)
    }

    @Test
    fun calculatorAndConverters_computeAccurateValuesAndRejectInvalidExpressions() {
        assertEquals("0.3", CalculatorEngine.formatBigDecimal(CalculatorEngine.evaluateExpression("0.1+0.2").getOrThrow()))
        assertEquals("20", CalculatorEngine.formatBigDecimal(CalculatorEngine.evaluateExpression("(2+3)*4").getOrThrow()))
        assertEquals("0.5", CalculatorEngine.formatBigDecimal(CalculatorEngine.evaluateExpression("50%").getOrThrow()))
        assertTrue(CalculatorEngine.evaluateExpression("10/0").isFailure)
        assertTrue(CalculatorEngine.evaluateExpression("(2+3").isFailure)

        val km = CalculatorEngine.lengthUnits.first { it.id == "km" }
        val m = CalculatorEngine.lengthUnits.first { it.id == "m" }
        assertEquals(1000.0, CalculatorEngine.convert(ConverterCategory.LENGTH, 1.0, km, m), 1e-6)

        val c = CalculatorEngine.temperatureUnits.first { it.id == "c" }
        val f = CalculatorEngine.temperatureUnits.first { it.id == "f" }
        assertEquals(212.0, CalculatorEngine.convert(ConverterCategory.TEMPERATURE, 100.0, c, f), 1e-6)

        val gb = CalculatorEngine.storageUnits.first { it.id == "gb" }
        val mb = CalculatorEngine.storageUnits.first { it.id == "mb" }
        assertEquals(1024.0, CalculatorEngine.convert(ConverterCategory.STORAGE, 1.0, gb, mb), 1e-6)

        val diff = CalculatorEngine.dateDifference(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31))
        assertEquals(30L, diff.totalDays)
        assertEquals(4L, diff.totalWeeks)
        assertEquals(2L, diff.remainingDaysAfterWeeks)
    }

    @Test
    fun scientificCalculator_evaluatesTrigLogsPowersFactorialAndRejectsInvalidDomains() {
        // Trig DEG & RAD
        assertEquals(0.5, CalculatorEngine.evaluateScientific("sin(30)", AngleMode.DEG).getOrThrow(), 1e-9)
        assertEquals(1.0, CalculatorEngine.evaluateScientific("cos(0)", AngleMode.DEG).getOrThrow(), 1e-9)
        assertEquals(45.0, CalculatorEngine.evaluateScientific("atan(1)", AngleMode.DEG).getOrThrow(), 1e-9)
        assertEquals(1.0, CalculatorEngine.evaluateScientific("sin(π/2)", AngleMode.RAD).getOrThrow(), 1e-9)
        assertEquals(PI / 6.0, CalculatorEngine.evaluateScientific("asin(0.5)", AngleMode.RAD).getOrThrow(), 1e-9)

        // Logs, roots, powers, factorial, mod, constants, sci notation
        assertEquals(2.0, CalculatorEngine.evaluateScientific("log10(100)", AngleMode.DEG).getOrThrow(), 1e-9)
        assertEquals(1.0, CalculatorEngine.evaluateScientific("ln(e)", AngleMode.DEG).getOrThrow(), 1e-9)
        assertEquals(9.0, CalculatorEngine.evaluateScientific("sqrt(81)", AngleMode.DEG).getOrThrow(), 1e-9)
        assertEquals(3.0, CalculatorEngine.evaluateScientific("cbrt(27)", AngleMode.DEG).getOrThrow(), 1e-9)
        assertEquals(120.0, CalculatorEngine.evaluateScientific("5!", AngleMode.DEG).getOrThrow(), 1e-9)
        assertEquals(8.0, CalculatorEngine.evaluateScientific("2^3", AngleMode.DEG).getOrThrow(), 1e-9)
        assertEquals(2.0, CalculatorEngine.evaluateScientific("17 mod 5", AngleMode.DEG).getOrThrow(), 1e-9)
        assertEquals(0.0003, CalculatorEngine.evaluateScientific("1.5E-4 * 2", AngleMode.DEG).getOrThrow(), 1e-12)
        assertEquals(2.0 * PI, CalculatorEngine.evaluateScientific("2π", AngleMode.RAD).getOrThrow(), 1e-9)

        // Domain & error guards
        assertTrue(CalculatorEngine.evaluateScientific("log10(-5)", AngleMode.DEG).isFailure)
        assertTrue(CalculatorEngine.evaluateScientific("ln(0)", AngleMode.DEG).isFailure)
        assertTrue(CalculatorEngine.evaluateScientific("sqrt(-9)", AngleMode.DEG).isFailure)
        assertTrue(CalculatorEngine.evaluateScientific("asin(1.5)", AngleMode.DEG).isFailure)
        assertTrue(CalculatorEngine.evaluateScientific("tan(90)", AngleMode.DEG).isFailure)
        assertTrue(CalculatorEngine.evaluateScientific("171!", AngleMode.DEG).isFailure)
        assertTrue(CalculatorEngine.evaluateScientific("10/0", AngleMode.DEG).isFailure)
    }

    @Test
    fun richTextEngineAndCodec_preserveSpansMalayalamEmojisAndExportCleanly() {
        var doc = RichDocument(
            text = "മലയാളം Rich Note 👍🏽\nSecond line",
            defaultFontFamily = RichFontFamily.SERIF,
            defaultFontSizeSp = 18,
        )
        // Bold "Rich" (indices 8..12) and color "Note" (indices 13..17)
        doc = RichTextEngine.toggleBold(doc, 8, 12)
        doc = RichTextEngine.setSpanTextColor(doc, 13, 17, 0xFFDC2626.toInt())
        doc = RichTextEngine.setHeadingForSelection(doc, 0, 5, RichHeading.H1)
        doc = RichTextEngine.setAlignmentForSelection(doc, 23, 30, RichAlignment.CENTER)

        assertEquals(2, doc.spans.size)
        assertTrue(doc.spans.any { it.start == 8 && it.end == 12 && it.bold })
        assertTrue(doc.spans.any { it.start == 13 && it.end == 17 && it.textColorArgb == 0xFFDC2626.toInt() })

        // Insert "Hi " at start -> existing spans shift right by 3 characters
        doc = RichTextEngine.applyTextEdit(doc, "Hi " + doc.text, TypingFormat())
        assertTrue(doc.spans.any { it.start == 11 && it.end == 15 && it.bold })
        assertTrue(doc.spans.any { it.start == 16 && it.end == 20 && it.textColorArgb == 0xFFDC2626.toInt() })

        // JSON round-trip with Malayalam + ZWJ/Emoji + spans + paragraph styles
        val encoded = RichDocumentCodec.encode(doc)
        val decoded = RichDocumentCodec.decode(encoded)
        assertEquals(doc.text, decoded.text)
        assertEquals(RichFontFamily.SERIF, decoded.defaultFontFamily)
        assertEquals(18, decoded.defaultFontSizeSp)
        assertEquals(doc.spans, decoded.spans)
        assertEquals(doc.paragraphs, decoded.paragraphs)

        // TXT & HTML exports preserve Malayalam & rich HTML tags
        val txt = NoteExporter.buildPlainTextExport("My Note", "Personal", decoded)
        assertTrue(txt.contains("മലയാളം"))
        assertTrue(txt.contains("My Note"))

        val html = NoteExporter.buildHtmlExport("My Note", "Personal", decoded, updatedAtMillis = 1_700_000_000_000L)
        assertTrue(html.contains("<h1"))
        assertTrue(html.contains("font-weight:bold"))
        assertTrue(html.contains("color:#DC2626"))
        assertTrue(html.contains("text-align:center"))
        assertTrue(html.contains("മലയാളം"))
    }

    @Test
    fun signatureJsonCodec_roundTripsStrokesWithColorAndWidth() {
        val strokes = listOf(
            SignatureStroke(
                points = listOf(SignaturePoint(0.1f, 0.2f), SignaturePoint(0.5f, 0.8f), SignaturePoint(0.9f, 0.3f)),
                colorArgb = 0xFF122A76.toInt(),
                strokeWidth = 7.5f,
            ),
            SignatureStroke(
                points = listOf(SignaturePoint(0.25f, 0.6f)),
                colorArgb = 0xFFDC2626.toInt(),
                strokeWidth = 12f,
            ),
        )
        val json = SignatureJsonCodec.encode(strokes)
        val decoded = SignatureJsonCodec.decode(json)
        assertEquals(2, decoded.size)
        assertEquals(3, decoded[0].points.size)
        assertEquals(0xFF122A76.toInt(), decoded[0].colorArgb)
        assertEquals(7.5f, decoded[0].strokeWidth, 0.01f)
        assertEquals(0xFFDC2626.toInt(), decoded[1].colorArgb)
        assertEquals(12f, decoded[1].strokeWidth, 0.01f)
    }

    @Test
    fun fileViewerResolver_identifiesSupportedAndUnsupportedTypes() {
        assertEquals(ViewerKind.PDF, resolveViewerKind("doc.pdf", "application/pdf"))
        assertEquals(ViewerKind.CSV, resolveViewerKind("data.csv", "text/csv"))
        assertEquals(ViewerKind.VIDEO, resolveViewerKind("clip.mp4", "video/mp4"))
        assertEquals(ViewerKind.UNSUPPORTED, resolveViewerKind("unknown.xyz", "application/octet-stream"))
        assertEquals("application/zip", FileManagerProcessor.guessMimeType("backup.zip"))
    }

    @Test
    fun themeMode_andOutputFolder_roundTripKeys() {
        ThemeMode.entries.forEach { mode -> assertEquals(mode, ThemeMode.fromKey(mode.storageKey)) }
        OutputFolderOption.entries.forEach { opt -> assertEquals(opt, OutputFolderOption.fromKey(opt.key)) }
        assertEquals("512 B", formatReadableBytes(512))
    }
}
