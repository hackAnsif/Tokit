package com.example.core.catalog

import com.example.core.model.SupportedFormatGroup
import com.example.core.model.ToolCategory
import com.example.core.model.ToolCategoryId
import com.example.core.model.ToolDefinition
import com.example.core.model.ToolIconType
import com.example.ui.theme.CategoryCalcColor
import com.example.ui.theme.CategoryFilesColor
import com.example.ui.theme.CategoryImageColor
import com.example.ui.theme.CategoryNotesColor
import com.example.ui.theme.CategoryPdfColor
import com.example.ui.theme.CategoryQrColor
import com.example.ui.theme.CategoryScannerColor
import com.example.ui.theme.CategoryTextColor
import com.example.ui.theme.CategoryZipColor

object ToolCatalog {

    val categories: List<ToolCategory> = listOf(
        ToolCategory(
            id = ToolCategoryId.PDF,
            title = "PDF Quick Tools",
            shortTitle = "PDF Tools",
            subtitle = "Compress, merge, split, sign & view",
            accentColor = CategoryPdfColor,
            scheduledStep = 3,
        ),
        ToolCategory(
            id = ToolCategoryId.IMAGE,
            title = "Image Tools",
            shortTitle = "Image Tools",
            subtitle = "Target KB, resize, crop, convert, EXIF",
            accentColor = CategoryImageColor,
            scheduledStep = 4,
        ),
        ToolCategory(
            id = ToolCategoryId.SCANNER,
            title = "Document Scanner",
            shortTitle = "Scanner",
            subtitle = "Edge detect, deskew, multi-page PDF",
            accentColor = CategoryScannerColor,
            scheduledStep = 5,
        ),
        ToolCategory(
            id = ToolCategoryId.FILES,
            title = "File Manager & Viewer",
            shortTitle = "Files",
            subtitle = "Browse SAF folders & native viewers",
            accentColor = CategoryFilesColor,
            scheduledStep = 2,
        ),
        ToolCategory(
            id = ToolCategoryId.ZIP,
            title = "ZIP Archive Tools",
            shortTitle = "ZIP Tools",
            subtitle = "Safe extract & create ZIP archives",
            accentColor = CategoryZipColor,
            scheduledStep = 6,
        ),
        ToolCategory(
            id = ToolCategoryId.QR,
            title = "QR Code Studio",
            shortTitle = "QR Tools",
            subtitle = "Offline QR generator & scanner",
            accentColor = CategoryQrColor,
            scheduledStep = 7,
        ),
        ToolCategory(
            id = ToolCategoryId.TEXT,
            title = "Text Tools",
            shortTitle = "Text Lab",
            subtitle = "Counters, case, clean, sort & Malayalam",
            accentColor = CategoryTextColor,
            scheduledStep = 8,
        ),
        ToolCategory(
            id = ToolCategoryId.CALCULATOR,
            title = "Calculator & Converter",
            shortTitle = "Calculator",
            subtitle = "Standard, scientific, units & dates",
            accentColor = CategoryCalcColor,
            scheduledStep = 8,
        ),
        ToolCategory(
            id = ToolCategoryId.NOTES,
            title = "Notes & Organizer",
            shortTitle = "Notes",
            subtitle = "Rich notes, attachments, to-do, shopping & reminders",
            accentColor = CategoryNotesColor,
            scheduledStep = 9,
        ),
    )

    val tools: List<ToolDefinition> = listOf(
        // Module 1: PDF Quick Tools (Step 3)
        ToolDefinition(
            id = "pdf_compress",
            title = "Compress PDF",
            shortTitle = "Compress PDF",
            subtitle = "Low, balanced, or high size reduction",
            categoryId = ToolCategoryId.PDF,
            iconType = ToolIconType.PDF_COMPRESS,
            keywords = listOf("compress pdf", "reduce pdf size", "shrink pdf", "smaller pdf", "application pdf"),
            scheduledStep = 3,
            workflowSummary = "Select PDF -> Choose compression level -> Preserve text/vectors -> Compare original vs output size -> Save or Share.",
            isQuickDefault = true,
        ),
        ToolDefinition(
            id = "pdf_merge",
            title = "Merge PDFs",
            shortTitle = "Merge PDF",
            subtitle = "Combine multiple PDF documents in order",
            categoryId = ToolCategoryId.PDF,
            iconType = ToolIconType.PDF_MERGE,
            keywords = listOf("merge pdf", "combine pdf", "join pdf", "append pdf"),
            scheduledStep = 3,
            workflowSummary = "Pick 2+ PDFs -> Reorder documents -> Merge locally -> Preview & Save.",
            isQuickDefault = true,
        ),
        ToolDefinition(
            id = "pdf_split",
            title = "Split PDF",
            shortTitle = "Split PDF",
            subtitle = "Extract selected pages or page ranges",
            categoryId = ToolCategoryId.PDF,
            iconType = ToolIconType.PDF_SPLIT,
            keywords = listOf("split pdf", "extract pages", "page range", "cut pdf"),
            scheduledStep = 3,
            workflowSummary = "Open PDF -> Pick page numbers or ranges -> Export clean PDF.",
        ),
        ToolDefinition(
            id = "pdf_from_images",
            title = "Images to PDF",
            shortTitle = "Img to PDF",
            subtitle = "Turn photos or scans into a single PDF",
            categoryId = ToolCategoryId.PDF,
            iconType = ToolIconType.PDF_FROM_IMAGES,
            keywords = listOf("images to pdf", "jpg to pdf", "png to pdf", "photos to pdf"),
            scheduledStep = 3,
            workflowSummary = "Select images via Photo Picker -> Order pages -> Build PDF locally.",
        ),
        ToolDefinition(
            id = "pdf_to_jpg",
            title = "PDF to JPG",
            shortTitle = "PDF to JPG",
            subtitle = "Render PDF pages as crisp JPG images",
            categoryId = ToolCategoryId.PDF,
            iconType = ToolIconType.PDF_TO_JPG,
            keywords = listOf("pdf to jpg", "pdf to image", "export pdf pages"),
            scheduledStep = 3,
            workflowSummary = "Choose PDF -> Select pages -> Export high-resolution JPG images.",
        ),
        ToolDefinition(
            id = "pdf_sign",
            title = "Visual PDF Signature",
            shortTitle = "Sign PDF",
            subtitle = "Draw or type a visual signature onto a page",
            categoryId = ToolCategoryId.PDF,
            iconType = ToolIconType.PDF_SIGN,
            keywords = listOf("sign pdf", "signature", "draw signature", "visual sign"),
            scheduledStep = 3,
            workflowSummary = "Open PDF -> Draw finger or typed signature -> Place on page -> Save (visual signature, not certificate-based).",
        ),
        ToolDefinition(
            id = "pdf_rotate",
            title = "Rotate PDF Pages",
            shortTitle = "Rotate PDF",
            subtitle = "Fix sideways or upside-down PDF pages",
            categoryId = ToolCategoryId.PDF,
            iconType = ToolIconType.PDF_ROTATE,
            keywords = listOf("rotate pdf", "turn pdf", "orientation"),
            scheduledStep = 3,
            workflowSummary = "Open PDF -> Rotate individual or all pages -> Save updated PDF.",
        ),
        ToolDefinition(
            id = "pdf_viewer",
            title = "PDF Reader",
            shortTitle = "PDF Viewer",
            subtitle = "Zoom, thumbnails, page jump & text search",
            categoryId = ToolCategoryId.PDF,
            iconType = ToolIconType.PDF_VIEWER,
            keywords = listOf("view pdf", "open pdf", "pdf reader", "search pdf"),
            scheduledStep = 3,
            workflowSummary = "Open any PDF -> Navigate pages, zoom, view thumbnails, search selectable text, or share.",
        ),
        ToolDefinition(
            id = "signature_maker",
            title = "Signature Maker",
            shortTitle = "Signatures",
            subtitle = "Draw, customize & export transparent PNG signatures",
            categoryId = ToolCategoryId.PDF,
            iconType = ToolIconType.SIGNATURE_MAKER,
            keywords = listOf("signature maker", "create signature", "draw signature", "transparent png", "digital signature", "sign"),
            scheduledStep = 9,
            workflowSummary = "Draw smooth strokes -> Customize pen color & thickness -> Save locally or export transparent PNG -> Reuse in PDF signing.",
            isQuickDefault = true,
        ),

        // Module 2: Image Tools (Step 4)
        ToolDefinition(
            id = "img_target_kb",
            title = "Compress to Target KB",
            shortTitle = "Target KB",
            subtitle = "Aim for 20 KB, 50 KB, 100 KB, 200 KB, 500 KB, 1 MB or custom",
            categoryId = ToolCategoryId.IMAGE,
            iconType = ToolIconType.IMAGE_TARGET_KB,
            keywords = listOf("make image 100 kb", "compress to kb", "100 kb", "50 kb", "20 kb", "200 kb", "500 kb", "target size"),
            scheduledStep = 4,
            workflowSummary = "Select photo -> Pick target KB preset or custom -> Iterative quality & dimension tuning -> View actual size & Save.",
            isQuickDefault = true,
        ),
        ToolDefinition(
            id = "img_compress",
            title = "Compress Image",
            shortTitle = "Compress Img",
            subtitle = "Reduce JPG, PNG, or WebP size with preview",
            categoryId = ToolCategoryId.IMAGE,
            iconType = ToolIconType.IMAGE_COMPRESS,
            keywords = listOf("compress image", "reduce photo size", "shrink photo"),
            scheduledStep = 4,
            workflowSummary = "Select image -> Adjust quality slider -> Inspect live preview & file size -> Save.",
        ),
        ToolDefinition(
            id = "img_resize",
            title = "Resize Image",
            shortTitle = "Resize",
            subtitle = "Scale width and height with aspect lock",
            categoryId = ToolCategoryId.IMAGE,
            iconType = ToolIconType.IMAGE_RESIZE,
            keywords = listOf("resize image", "dimensions", "pixels", "scale photo"),
            scheduledStep = 4,
            workflowSummary = "Pick image -> Set width/height or percentage -> Preview dimensions -> Save.",
        ),
        ToolDefinition(
            id = "img_crop",
            title = "Crop Image",
            shortTitle = "Crop",
            subtitle = "Freeform or aspect-ratio cropping",
            categoryId = ToolCategoryId.IMAGE,
            iconType = ToolIconType.IMAGE_CROP,
            keywords = listOf("crop image", "trim photo", "aspect ratio"),
            scheduledStep = 4,
            workflowSummary = "Pick image -> Drag crop bounds -> Preview -> Export.",
        ),
        ToolDefinition(
            id = "img_passport",
            title = "Passport Photo Crop",
            shortTitle = "Passport Crop",
            subtitle = "Standard passport & ID framing presets",
            categoryId = ToolCategoryId.IMAGE,
            iconType = ToolIconType.IMAGE_PASSPORT,
            keywords = listOf("passport photo", "id photo", "visa photo", "passport crop"),
            scheduledStep = 4,
            workflowSummary = "Pick portrait -> Choose standard passport preset -> Frame & crop -> Save.",
        ),
        ToolDefinition(
            id = "img_rotate",
            title = "Rotate Image",
            shortTitle = "Rotate Img",
            subtitle = "Rotate 90° / 180° / 270° or flip",
            categoryId = ToolCategoryId.IMAGE,
            iconType = ToolIconType.IMAGE_ROTATE,
            keywords = listOf("rotate image", "flip photo", "orientation"),
            scheduledStep = 4,
            workflowSummary = "Pick image -> Rotate or flip -> Save.",
        ),
        ToolDefinition(
            id = "img_png_to_jpg",
            title = "Convert PNG to JPG",
            shortTitle = "PNG -> JPG",
            subtitle = "Real bitmap re-encoding to JPG",
            categoryId = ToolCategoryId.IMAGE,
            iconType = ToolIconType.IMAGE_CONVERT,
            keywords = listOf("convert png to jpg", "png to jpeg", "png to jpg"),
            scheduledStep = 4,
            workflowSummary = "Select PNG -> Choose quality -> Re-encode cleanly to JPG -> Save.",
        ),
        ToolDefinition(
            id = "img_jpg_to_png",
            title = "Convert JPG to PNG",
            shortTitle = "JPG -> PNG",
            subtitle = "Lossless PNG re-encoding",
            categoryId = ToolCategoryId.IMAGE,
            iconType = ToolIconType.IMAGE_CONVERT,
            keywords = listOf("convert jpg to png", "jpeg to png", "jpg to png"),
            scheduledStep = 4,
            workflowSummary = "Select JPG -> Re-encode as lossless PNG -> Save.",
        ),
        ToolDefinition(
            id = "img_jpg_to_webp",
            title = "Convert JPG to WebP",
            shortTitle = "JPG -> WebP",
            subtitle = "Modern compact WebP encoding",
            categoryId = ToolCategoryId.IMAGE,
            iconType = ToolIconType.IMAGE_CONVERT,
            keywords = listOf("convert jpg to webp", "jpg to webp", "webp"),
            scheduledStep = 4,
            workflowSummary = "Select JPG -> Encode to WebP -> Compare output size -> Save.",
        ),
        ToolDefinition(
            id = "img_webp_to_jpg",
            title = "Convert WebP to JPG",
            shortTitle = "WebP -> JPG",
            subtitle = "Universal JPG compatibility export",
            categoryId = ToolCategoryId.IMAGE,
            iconType = ToolIconType.IMAGE_CONVERT,
            keywords = listOf("convert webp to jpg", "webp to jpg", "webp to jpeg"),
            scheduledStep = 4,
            workflowSummary = "Select WebP -> Re-encode to JPG -> Save.",
        ),
        ToolDefinition(
            id = "img_strip_exif",
            title = "Remove EXIF & GPS",
            shortTitle = "Strip EXIF",
            subtitle = "Erase camera model, date & GPS location tags",
            categoryId = ToolCategoryId.IMAGE,
            iconType = ToolIconType.IMAGE_STRIP_EXIF,
            keywords = listOf("remove exif", "gps metadata", "strip metadata", "privacy photo"),
            scheduledStep = 4,
            workflowSummary = "Pick photo -> Inspect EXIF tags -> Strip location & device metadata -> Save clean copy.",
        ),

        // Module 3: Document Scanner (Step 5)
        ToolDefinition(
            id = "scan_document",
            title = "Scan Document",
            shortTitle = "Scan Doc",
            subtitle = "Multi-page camera capture, perspective fix & PDF/JPG export",
            categoryId = ToolCategoryId.SCANNER,
            iconType = ToolIconType.SCAN_DOCUMENT,
            keywords = listOf("scan document", "scanner", "paper scan", "camera scan", "receipt scan"),
            scheduledStep = 5,
            workflowSummary = "Capture pages -> Auto/manual crop & perspective fix -> Color/Grayscale/B&W filter -> Reorder -> Export PDF or JPG.",
            isQuickDefault = true,
        ),

        // Module 4: File Manager & Viewer (Step 2)
        ToolDefinition(
            id = "file_browse",
            title = "Browse Files & Folders",
            shortTitle = "Browse Files",
            subtitle = "SAF folder browser, search, sort & native viewers",
            categoryId = ToolCategoryId.FILES,
            iconType = ToolIconType.FILE_BROWSE,
            keywords = listOf("file manager", "browse files", "folders", "open file", "rename file", "csv", "txt", "mp4"),
            scheduledStep = 2,
            workflowSummary = "Grant SAF folder access -> Browse, sort, filter, rename, copy, move, share, or open in built-in viewers.",
        ),

        // Module 5: ZIP Tools (Step 6)
        ToolDefinition(
            id = "zip_extract",
            title = "Extract ZIP Archive",
            shortTitle = "Extract ZIP",
            subtitle = "Inspect contents & safely unzip files offline",
            categoryId = ToolCategoryId.ZIP,
            iconType = ToolIconType.ZIP_EXTRACT,
            keywords = listOf("extract zip", "unzip", "open zip", "archive"),
            scheduledStep = 6,
            workflowSummary = "Pick ZIP -> Browse archive tree -> Select all or specific files -> Safe Zip-Slip-protected extraction.",
        ),
        ToolDefinition(
            id = "zip_create",
            title = "Create ZIP Archive",
            shortTitle = "Create ZIP",
            subtitle = "Package multiple files into a single ZIP",
            categoryId = ToolCategoryId.ZIP,
            iconType = ToolIconType.ZIP_CREATE,
            keywords = listOf("create zip", "compress zip", "zip files", "make zip"),
            scheduledStep = 6,
            workflowSummary = "Select multiple files -> Choose archive name -> Compress locally -> Save or Share.",
        ),

        // Module 6: QR Code Tools (Step 7)
        ToolDefinition(
            id = "qr_create",
            title = "Create QR Code",
            shortTitle = "Create QR",
            subtitle = "Text, URL, Wi-Fi, Contact & Email QR in PNG",
            categoryId = ToolCategoryId.QR,
            iconType = ToolIconType.QR_GENERATE,
            keywords = listOf("create qr", "qr generator", "make qr code", "wifi qr", "url qr"),
            scheduledStep = 7,
            workflowSummary = "Choose QR type -> Enter details -> Pick colors & size -> Preview, Save PNG or Share.",
        ),
        ToolDefinition(
            id = "qr_scan",
            title = "Scan QR Code",
            shortTitle = "Scan QR",
            subtitle = "Camera or saved image QR decoding offline",
            categoryId = ToolCategoryId.QR,
            iconType = ToolIconType.QR_SCAN,
            keywords = listOf("scan qr", "qr scanner", "read qr", "qr from image"),
            scheduledStep = 7,
            workflowSummary = "Scan via camera or pick image -> View decoded content safely (no auto-open) -> Copy text.",
        ),

        // Module 7: Text Tools (Step 8)
        ToolDefinition(
            id = "text_lab",
            title = "Text Editor & Counters",
            shortTitle = "Text Tools",
            subtitle = "Word/char/sentence/line counts, case, cleanup, find & replace",
            categoryId = ToolCategoryId.TEXT,
            iconType = ToolIconType.TEXT_EDITOR,
            keywords = listOf("word counter", "character counter", "uppercase", "lowercase", "title case", "remove duplicate lines", "sort lines", "find and replace", "malayalam"),
            scheduledStep = 8,
            workflowSummary = "Type or paste text (full Unicode, Malayalam & emoji safe) -> View live counts -> Apply transforms -> Copy or Share.",
        ),

        // Module 8: Calculator & Converter (Step 8)
        ToolDefinition(
            id = "calc_standard",
            title = "Calculator",
            shortTitle = "Calculator",
            subtitle = "Arithmetic, percentages, parentheses & decimals",
            categoryId = ToolCategoryId.CALCULATOR,
            iconType = ToolIconType.CALC_ARITHMETIC,
            keywords = listOf("calculator", "math", "percentage", "arithmetic"),
            scheduledStep = 8,
            workflowSummary = "Enter expressions with parentheses, decimals & percentages -> Accurate instant evaluation.",
        ),
        ToolDefinition(
            id = "calc_scientific",
            title = "Scientific Calculator",
            shortTitle = "Scientific",
            subtitle = "Trig (DEG/RAD), logs, powers, factorial, roots & memory",
            categoryId = ToolCategoryId.CALCULATOR,
            iconType = ToolIconType.CALC_SCIENTIFIC,
            keywords = listOf("scientific calculator", "sin", "cos", "tan", "log", "ln", "sqrt", "factorial", "deg", "rad", "memory"),
            scheduledStep = 9,
            workflowSummary = "Switch DEG/RAD -> Compute trig, hyperbolic, log, roots, factorial & memory operations offline.",
            isQuickDefault = true,
        ),
        ToolDefinition(
            id = "unit_converter",
            title = "Unit Converter",
            shortTitle = "Converters",
            subtitle = "Length, weight, temperature & digital storage",
            categoryId = ToolCategoryId.CALCULATOR,
            iconType = ToolIconType.UNIT_CONVERTER,
            keywords = listOf("unit converter", "length", "weight", "temperature", "celsius", "fahrenheit", "storage", "mb to gb"),
            scheduledStep = 8,
            workflowSummary = "Pick unit category -> Enter value -> View accurate conversions across all units.",
        ),
        ToolDefinition(
            id = "date_calculator",
            title = "Date Calculator",
            shortTitle = "Date Diff",
            subtitle = "Exact difference & days between two dates",
            categoryId = ToolCategoryId.CALCULATOR,
            iconType = ToolIconType.DATE_CALCULATOR,
            keywords = listOf("date calculator", "days between dates", "date difference", "age calculator"),
            scheduledStep = 8,
            workflowSummary = "Pick start and end dates -> View total days, weeks, and calendar breakdown.",
        ),

        // Module 9: Notes & Personal Organizer
        ToolDefinition(
            id = "notes_organizer",
            title = "Notes & Organizer",
            shortTitle = "Organizer",
            subtitle = "Rich notes, to-do lists, shopping lists & reminders",
            categoryId = ToolCategoryId.NOTES,
            iconType = ToolIconType.NOTES_ORGANIZER,
            keywords = listOf("notes", "organizer", "rich text", "todo", "shopping list", "reminders", "personal organizer"),
            scheduledStep = 9,
            workflowSummary = "Manage rich-text notes with attachments, task lists, shopping lists & offline alarm reminders.",
            isQuickDefault = true,
        ),
        ToolDefinition(
            id = "rich_notes",
            title = "Rich Notes Editor",
            shortTitle = "Rich Notes",
            subtitle = "Formatted notes, colours, headings, attachments & PDF/HTML export",
            categoryId = ToolCategoryId.NOTES,
            iconType = ToolIconType.NOTE_RICH_EDITOR,
            keywords = listOf("rich notes", "rich text editor", "note editor", "export html", "export pdf", "attach file", "malayalam notes"),
            scheduledStep = 9,
            workflowSummary = "Create & edit rich notes -> Apply headings, styles, colors & attachments -> Auto-save & export TXT/HTML/PDF.",
        ),
        ToolDefinition(
            id = "todo_lists",
            title = "To-Do Lists",
            shortTitle = "To-Do",
            subtitle = "Task lists with priorities, due dates & progress tracking",
            categoryId = ToolCategoryId.NOTES,
            iconType = ToolIconType.TODO_LIST,
            keywords = listOf("todo", "to-do", "tasks", "checklist", "due date", "priority"),
            scheduledStep = 9,
            workflowSummary = "Organize multiple task lists -> Set priority & due dates -> Reorder, sort & track completion.",
        ),
        ToolDefinition(
            id = "shopping_lists",
            title = "Shopping Lists",
            shortTitle = "Shopping",
            subtitle = "Groceries & shopping lists with quantities and units",
            categoryId = ToolCategoryId.NOTES,
            iconType = ToolIconType.SHOPPING_LIST,
            keywords = listOf("shopping list", "groceries", "items", "buy", "quantities"),
            scheduledStep = 9,
            workflowSummary = "Create shopping lists -> Add items with quantity & unit -> Check off purchased items.",
        ),
        ToolDefinition(
            id = "offline_reminders",
            title = "Offline Reminders",
            shortTitle = "Reminders",
            subtitle = "Local date & time alarm notifications with reboot restore",
            categoryId = ToolCategoryId.NOTES,
            iconType = ToolIconType.REMINDER,
            keywords = listOf("reminder", "alarm", "notification", "schedule", "offline reminder"),
            scheduledStep = 9,
            workflowSummary = "Schedule local reminders -> Automatically persisted & restored across restarts offline.",
        ),
    )

    val supportedFormats: List<SupportedFormatGroup> = listOf(
        SupportedFormatGroup(
            moduleName = "PDF Quick Tools & Signatures",
            formats = "PDF (.pdf), JPG/PNG images, Transparent PNG Signatures",
            notes = "Visual signatures only; certificate-based digital signatures are not included.",
        ),
        SupportedFormatGroup(
            moduleName = "Image Tools",
            formats = "JPG, JPEG, PNG, WebP, BMP",
            notes = "Real pixel/encoder processing with transparency handling and EXIF removal.",
        ),
        SupportedFormatGroup(
            moduleName = "Notes & Personal Organizer",
            formats = "Structured Rich Notes (TXT, HTML, PDF export) & SAF File Attachments",
            notes = "Full Unicode/Malayalam support with private offline attachment storage.",
        ),
        SupportedFormatGroup(
            moduleName = "File Manager & Viewers",
            formats = "PDF, JPG, PNG, WebP, TXT, CSV, MP4, Android-supported audio",
            notes = "Unsupported files prompt to open with another installed app.",
        ),
        SupportedFormatGroup(
            moduleName = "ZIP Archive Tools",
            formats = "ZIP (.zip) only",
            notes = "RAR and encrypted multi-volume archives are not included in v1.0.",
        ),
        SupportedFormatGroup(
            moduleName = "QR Code Studio",
            formats = "QR Code (PNG export)",
            notes = "Supports plain text, URL, Wi-Fi, Contact, and Email offline.",
        ),
        SupportedFormatGroup(
            moduleName = "Text Tools",
            formats = "UTF-8 Plain Text (full Unicode, Malayalam, Emoji)",
            notes = "Grapheme-safe handling without corrupting complex scripts.",
        ),
    )

    fun categoryById(id: ToolCategoryId): ToolCategory =
        categories.first { it.id == id }

    fun toolById(id: String): ToolDefinition? =
        tools.firstOrNull { it.id == id }

    fun toolsForCategory(categoryId: ToolCategoryId): List<ToolDefinition> =
        tools.filter { it.categoryId == categoryId }

    fun defaultQuickTools(): List<ToolDefinition> =
        tools.filter { it.isQuickDefault }

    fun searchTools(rawQuery: String): List<ToolDefinition> {
        val query = rawQuery.trim().lowercase()
        if (query.isEmpty()) return emptyList()
        val tokens = query.split(Regex("\\s+")).filter { it.isNotBlank() }

        return tools
            .mapNotNull { tool ->
                val titleLower = tool.title.lowercase()
                val shortLower = tool.shortTitle.lowercase()
                val subtitleLower = tool.subtitle.lowercase()
                val keywordsLower = tool.keywords.map { it.lowercase() }
                val categoryLower = categoryById(tool.categoryId).title.lowercase()
                val haystack = buildString {
                    append(titleLower).append(' ')
                    append(shortLower).append(' ')
                    append(subtitleLower).append(' ')
                    append(categoryLower).append(' ')
                    keywordsLower.forEach { append(it).append(' ') }
                }

                val allTokensMatch = tokens.all { token -> haystack.contains(token) }
                if (!allTokensMatch) return@mapNotNull null

                var score = 0
                if (titleLower == query || shortLower == query) score += 100
                if (keywordsLower.any { it == query }) score += 90
                if (titleLower.startsWith(query)) score += 70
                if (titleLower.contains(query)) score += 50
                if (keywordsLower.any { it.contains(query) }) score += 45
                score += tokens.count { titleLower.contains(it) } * 15
                score += tokens.count { kw -> keywordsLower.any { it.contains(kw) } } * 10
                tool to score
            }
            .sortedWith(compareByDescending<Pair<ToolDefinition, Int>> { it.second }.thenBy { it.first.title })
            .map { it.first }
    }
}
