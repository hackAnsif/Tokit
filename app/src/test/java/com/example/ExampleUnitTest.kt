package com.example

import com.example.core.catalog.ToolCatalog
import com.example.core.data.repository.OutputFolderOption
import com.example.core.model.ThemeMode
import com.example.core.ui.components.formatReadableBytes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun catalog_hasEightCategories_andValidToolLinks() {
        assertEquals(8, ToolCatalog.categories.size)
        assertTrue(ToolCatalog.tools.isNotEmpty())
        ToolCatalog.tools.forEach { tool ->
            // Verify every tool resolves to a valid category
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
            assertEquals(
                "Expected '$expectedToolId' as top match for '$query'",
                expectedToolId,
                results.first().id,
            )
        }
    }

    @Test
    fun themeMode_andOutputFolder_roundTripKeys() {
        ThemeMode.entries.forEach { mode ->
            assertEquals(mode, ThemeMode.fromKey(mode.storageKey))
        }
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromKey(null))

        OutputFolderOption.entries.forEach { option ->
            assertEquals(option, OutputFolderOption.fromKey(option.key))
        }
        assertEquals(OutputFolderOption.DOCUMENTS, OutputFolderOption.fromKey(null))
    }

    @Test
    fun formatReadableBytes_formatsExpectedUnits() {
        assertEquals("512 B", formatReadableBytes(512))
        assertEquals("1.5 KB", formatReadableBytes(1536))
        assertEquals("2.0 MB", formatReadableBytes(2L * 1024L * 1024L))
    }
}
