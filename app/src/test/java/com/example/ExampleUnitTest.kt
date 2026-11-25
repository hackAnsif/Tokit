package com.example

import com.example.core.catalog.ToolCatalog
import com.example.core.data.repository.OutputFolderOption
import com.example.core.model.ThemeMode
import com.example.core.ui.components.formatReadableBytes
import com.example.feature.calculator.CalculatorEngine
import com.example.feature.calculator.ConverterCategory
import com.example.feature.files.FileManagerProcessor
import com.example.feature.files.ViewerKind
import com.example.feature.files.resolveViewerKind
import com.example.feature.pdf.PdfProcessor
import com.example.feature.qr.QrProcessor
import com.example.feature.text.TextProcessor
import com.example.feature.zip.ZipProcessor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ExampleUnitTest {

    @Test
    fun catalog_hasEightCategories_andValidToolLinks() {
        assertEquals(8, ToolCatalog.categories.size)
        assertEquals(29, ToolCatalog.tools.size)
        ToolCatalog.tools.forEach { tool ->
            val category = ToolCatalog.categoryById(tool.categoryId)
            assertEquals(tool.categoryId, category.id)
        }
    }

    @Test
    fun localSearch_matchesPromptExampleQueries() {
        val queries = listOf(
            "Compress PDF" to "pdf_compress",
            "Make image 100 KB" to "img_target_kb",
            "Convert PNG to JPG" to "img_png_to_jpg",
            "Merge PDF" to "pdf_merge",
            "Create QR" to "qr_create",
            "Extract ZIP" to "zip_extract",
            "Scan document" to "scan_document",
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
