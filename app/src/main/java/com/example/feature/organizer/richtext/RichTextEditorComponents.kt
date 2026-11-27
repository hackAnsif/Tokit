package com.example.feature.organizer.richtext

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatAlignLeft
import androidx.compose.material.icons.automirrored.filled.FormatAlignRight
import androidx.compose.material.icons.automirrored.filled.FormatIndentDecrease
import androidx.compose.material.icons.automirrored.filled.FormatIndentIncrease
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.FormatAlignCenter
import androidx.compose.material.icons.filled.FormatAlignJustify
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatClear
import androidx.compose.material.icons.filled.FormatColorFill
import androidx.compose.material.icons.filled.FormatColorText
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.FormatStrikethrough
import androidx.compose.material.icons.filled.FormatUnderlined
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.ui.components.OmniColorPickerDialog
import com.example.ui.theme.LocalOmniKitColors

val noteTextColorPresets = listOf(
    0xFF111827.toInt(), // Charcoal Black
    0xFF1E40AF.toInt(), // Deep Blue
    0xFFDC2626.toInt(), // Red
    0xFF047857.toInt(), // Emerald Green
    0xFF7C3AED.toInt(), // Purple
    0xFFD97706.toInt(), // Amber
    0xFF0F766E.toInt(), // Teal
)

val noteHighlightPresets = listOf(
    0xFFFEF08A.toInt(), // Warm Yellow
    0xFFBBF7D0.toInt(), // Mint Green
    0xFFBAE6FD.toInt(), // Sky Blue
    0xFFFBCFE8.toInt(), // Rose Pink
    0xFFE9D5FF.toInt(), // Lavender
    0xFFFED7AA.toInt(), // Peach
)

@Composable
fun RichTextFormattingToolbar(
    document: RichDocument,
    selectionStart: Int,
    selectionEnd: Int,
    typingFormat: TypingFormat,
    canUndo: Boolean,
    canRedo: Boolean,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onToggleBold: () -> Unit,
    onToggleItalic: () -> Unit,
    onToggleUnderline: () -> Unit,
    onToggleStrikethrough: () -> Unit,
    onSetHeading: (RichHeading) -> Unit,
    onSetAlignment: (RichAlignment) -> Unit,
    onToggleBullets: () -> Unit,
    onToggleNumbered: () -> Unit,
    onIndent: (Int) -> Unit,
    onSetFontSize: (Int) -> Unit,
    onSetFontFamily: (RichFontFamily) -> Unit,
    onSetLineSpacing: (Float) -> Unit,
    onSetTextColor: (Int?) -> Unit,
    onSetHighlightColor: (Int?) -> Unit,
    onClearFormatting: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extColors = LocalOmniKitColors.current
    var showHeadingMenu by remember { mutableStateOf(false) }
    var showFontMenu by remember { mutableStateOf(false) }
    var showSizeMenu by remember { mutableStateOf(false) }
    var showSpacingMenu by remember { mutableStateOf(false) }
    var showTextColorDialog by remember { mutableStateOf(false) }
    var showHighlightDialog by remember { mutableStateOf(false) }
    var showPaletteStrip by remember { mutableStateOf<Int?>(null) } // 1 = text, 2 = highlight

    val activeParagraph = remember(document, selectionStart, selectionEnd) {
        val indices = RichTextEngine.paragraphIndicesForSelection(document.text, selectionStart, selectionEnd)
        RichTextEngine.styleForParagraph(document, indices.first)
    }

    val activeSelectionSpan = remember(document, selectionStart, selectionEnd) {
        val lo = minOf(selectionStart, selectionEnd)
        val hi = maxOf(selectionStart, selectionEnd)
        if (hi > lo) {
            document.spans.firstOrNull { it.start < hi && it.end > lo }
        } else {
            null
        }
    }

    val isBold = activeSelectionSpan?.bold ?: typingFormat.bold
    val isItalic = activeSelectionSpan?.italic ?: typingFormat.italic
    val isUnderline = activeSelectionSpan?.underline ?: typingFormat.underline
    val isStrike = activeSelectionSpan?.strikethrough ?: typingFormat.strikethrough

    if (showTextColorDialog) {
        OmniColorPickerDialog(
            title = "Text Color",
            initialColorArgb = activeSelectionSpan?.textColorArgb ?: typingFormat.textColorArgb ?: noteTextColorPresets.first(),
            presetColors = noteTextColorPresets,
            allowClearOption = true,
            onClearColor = { onSetTextColor(null) },
            onConfirm = { onSetTextColor(it) },
            onDismiss = { showTextColorDialog = false },
        )
    }

    if (showHighlightDialog) {
        OmniColorPickerDialog(
            title = "Highlight Color",
            initialColorArgb = activeSelectionSpan?.highlightColorArgb ?: typingFormat.highlightColorArgb ?: noteHighlightPresets.first(),
            presetColors = noteHighlightPresets,
            allowClearOption = true,
            onClearColor = { onSetHighlightColor(null) },
            onConfirm = { onSetHighlightColor(it) },
            onDismiss = { showHighlightDialog = false },
        )
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, extColors.cardBorder),
    ) {
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            // Row 1: Undo/Redo, Inline B/I/U/S, Text Color, Highlight Color, Clear Formatting
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                ToolbarIconToggle(
                    icon = Icons.AutoMirrored.Filled.Undo,
                    contentDescription = "Undo",
                    selected = false,
                    enabled = canUndo,
                    onClick = onUndo,
                    testTag = "rt_undo",
                )
                ToolbarIconToggle(
                    icon = Icons.AutoMirrored.Filled.Redo,
                    contentDescription = "Redo",
                    selected = false,
                    enabled = canRedo,
                    onClick = onRedo,
                    testTag = "rt_redo",
                )
                Spacer(Modifier.width(4.dp))
                ToolbarIconToggle(
                    icon = Icons.Filled.FormatBold,
                    contentDescription = "Bold",
                    selected = isBold,
                    onClick = onToggleBold,
                    testTag = "rt_bold",
                )
                ToolbarIconToggle(
                    icon = Icons.Filled.FormatItalic,
                    contentDescription = "Italic",
                    selected = isItalic,
                    onClick = onToggleItalic,
                    testTag = "rt_italic",
                )
                ToolbarIconToggle(
                    icon = Icons.Filled.FormatUnderlined,
                    contentDescription = "Underline",
                    selected = isUnderline,
                    onClick = onToggleUnderline,
                    testTag = "rt_underline",
                )
                ToolbarIconToggle(
                    icon = Icons.Filled.FormatStrikethrough,
                    contentDescription = "Strikethrough",
                    selected = isStrike,
                    onClick = onToggleStrikethrough,
                    testTag = "rt_strike",
                )
                ToolbarIconToggle(
                    icon = Icons.Filled.FormatColorText,
                    contentDescription = "Text Color",
                    selected = showPaletteStrip == 1 || (activeSelectionSpan?.textColorArgb ?: typingFormat.textColorArgb) != null,
                    onClick = { showPaletteStrip = if (showPaletteStrip == 1) null else 1 },
                    testTag = "rt_text_color",
                )
                ToolbarIconToggle(
                    icon = Icons.Filled.FormatColorFill,
                    contentDescription = "Highlight Color",
                    selected = showPaletteStrip == 2 || (activeSelectionSpan?.highlightColorArgb ?: typingFormat.highlightColorArgb) != null,
                    onClick = { showPaletteStrip = if (showPaletteStrip == 2) null else 2 },
                    testTag = "rt_highlight",
                )
                ToolbarIconToggle(
                    icon = Icons.Filled.FormatClear,
                    contentDescription = "Clear Formatting",
                    selected = false,
                    onClick = onClearFormatting,
                    testTag = "rt_clear",
                )
            }

            // Optional Quick Color Strip when Text Color or Highlight is tapped
            if (showPaletteStrip != null) {
                val isHighlight = showPaletteStrip == 2
                val presets = if (isHighlight) noteHighlightPresets else noteTextColorPresets
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = if (isHighlight) "Highlight:" else "Color:",
                        style = MaterialTheme.typography.labelMedium,
                    )
                    TextButton(
                        onClick = {
                            if (isHighlight) onSetHighlightColor(null) else onSetTextColor(null)
                        },
                    ) { Text("Default") }
                    presets.forEach { argb ->
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(argb))
                                .border(1.dp, Color.Gray.copy(alpha = 0.45f), CircleShape)
                                .clickable {
                                    if (isHighlight) onSetHighlightColor(argb) else onSetTextColor(argb)
                                },
                        )
                    }
                    IconButton(
                        onClick = {
                            if (isHighlight) showHighlightDialog = true else showTextColorDialog = true
                        },
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(Icons.Filled.ColorLens, contentDescription = "Custom color", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            HorizontalDivider(color = extColors.cardBorder.copy(alpha = 0.6f))

            // Row 2: Heading, Lists, Indent, Align, Size, Font, Spacing
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box {
                    FilterChip(
                        selected = activeParagraph.heading != RichHeading.PARAGRAPH,
                        onClick = { showHeadingMenu = true },
                        label = { Text(activeParagraph.heading.label, fontWeight = FontWeight.SemiBold) },
                        modifier = Modifier.testTag("rt_heading"),
                    )
                    DropdownMenu(expanded = showHeadingMenu, onDismissRequest = { showHeadingMenu = false }) {
                        RichHeading.entries.forEach { h ->
                            DropdownMenuItem(
                                text = { Text(h.label) },
                                onClick = {
                                    onSetHeading(h)
                                    showHeadingMenu = false
                                },
                            )
                        }
                    }
                }

                ToolbarIconToggle(
                    icon = Icons.AutoMirrored.Filled.FormatListBulleted,
                    contentDescription = "Bullet list",
                    selected = activeParagraph.listType == RichListType.BULLET,
                    onClick = onToggleBullets,
                    testTag = "rt_bullets",
                )
                ToolbarIconToggle(
                    icon = Icons.Filled.FormatListNumbered,
                    contentDescription = "Numbered list",
                    selected = activeParagraph.listType == RichListType.NUMBERED,
                    onClick = onToggleNumbered,
                    testTag = "rt_numbered",
                )
                ToolbarIconToggle(
                    icon = Icons.AutoMirrored.Filled.FormatIndentDecrease,
                    contentDescription = "Decrease indent",
                    selected = false,
                    enabled = activeParagraph.indentLevel > 0,
                    onClick = { onIndent(-1) },
                )
                ToolbarIconToggle(
                    icon = Icons.AutoMirrored.Filled.FormatIndentIncrease,
                    contentDescription = "Increase indent",
                    selected = activeParagraph.indentLevel > 0,
                    onClick = { onIndent(1) },
                )

                ToolbarIconToggle(
                    icon = Icons.AutoMirrored.Filled.FormatAlignLeft,
                    contentDescription = "Align left",
                    selected = activeParagraph.alignment == RichAlignment.LEFT,
                    onClick = { onSetAlignment(RichAlignment.LEFT) },
                )
                ToolbarIconToggle(
                    icon = Icons.Filled.FormatAlignCenter,
                    contentDescription = "Align center",
                    selected = activeParagraph.alignment == RichAlignment.CENTER,
                    onClick = { onSetAlignment(RichAlignment.CENTER) },
                )
                ToolbarIconToggle(
                    icon = Icons.AutoMirrored.Filled.FormatAlignRight,
                    contentDescription = "Align right",
                    selected = activeParagraph.alignment == RichAlignment.RIGHT,
                    onClick = { onSetAlignment(RichAlignment.RIGHT) },
                )
                ToolbarIconToggle(
                    icon = Icons.Filled.FormatAlignJustify,
                    contentDescription = "Justify",
                    selected = activeParagraph.alignment == RichAlignment.JUSTIFY,
                    onClick = { onSetAlignment(RichAlignment.JUSTIFY) },
                )

                // Font Size selector
                Box {
                    val curSize = activeSelectionSpan?.fontSizeSp ?: typingFormat.fontSizeSp ?: document.defaultFontSizeSp
                    FilterChip(
                        selected = false,
                        onClick = { showSizeMenu = true },
                        label = { Text("${curSize}pt") },
                    )
                    DropdownMenu(expanded = showSizeMenu, onDismissRequest = { showSizeMenu = false }) {
                        listOf(12, 14, 16, 18, 20, 24, 28).forEach { sz ->
                            DropdownMenuItem(
                                text = { Text("${sz} pt") },
                                onClick = {
                                    onSetFontSize(sz)
                                    showSizeMenu = false
                                },
                            )
                        }
                    }
                }

                // Font Family selector
                Box {
                    FilterChip(
                        selected = document.defaultFontFamily != RichFontFamily.SANS_SERIF,
                        onClick = { showFontMenu = true },
                        label = { Text(document.defaultFontFamily.label) },
                    )
                    DropdownMenu(expanded = showFontMenu, onDismissRequest = { showFontMenu = false }) {
                        RichFontFamily.entries.forEach { fam ->
                            DropdownMenuItem(
                                text = { Text(fam.label) },
                                onClick = {
                                    onSetFontFamily(fam)
                                    showFontMenu = false
                                },
                            )
                        }
                    }
                }

                // Line spacing selector
                Box {
                    FilterChip(
                        selected = false,
                        onClick = { showSpacingMenu = true },
                        label = { Text("${String.format("%.1f", document.defaultLineSpacing)}x") },
                    )
                    DropdownMenu(expanded = showSpacingMenu, onDismissRequest = { showSpacingMenu = false }) {
                        listOf(1.1f to "Compact (1.1x)", 1.35f to "Normal (1.35x)", 1.6f to "Relaxed (1.6x)", 2.0f to "Double (2.0x)")
                            .forEach { (mult, label) ->
                                DropdownMenuItem(
                                    text = { Text(label) },
                                    onClick = {
                                        onSetLineSpacing(mult)
                                        showSpacingMenu = false
                                    },
                                )
                            }
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolbarIconToggle(
    icon: ImageVector,
    contentDescription: String,
    selected: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
    testTag: String? = null,
) {
    val mod = Modifier
        .size(40.dp)
        .let { if (testTag != null) it.testTag(testTag) else it }
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = mod,
        colors = IconButtonDefaults.iconButtonColors(
            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
            contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        ),
    ) {
        Icon(icon, contentDescription = contentDescription, modifier = Modifier.size(20.dp))
    }
}

@Composable
fun RichTextEditorSurface(
    document: RichDocument,
    fieldValue: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    modifier: Modifier = Modifier,
) {
    val extColors = LocalOmniKitColors.current
    val defaultTextColor = MaterialTheme.colorScheme.onSurface

    val styledAnnotated = remember(document, defaultTextColor) {
        RichTextEngine.toAnnotatedString(document, defaultTextColor)
    }

    val visualTransformation = remember(styledAnnotated, document.text) {
        VisualTransformation { original ->
            val display = if (styledAnnotated.text == original.text) {
                styledAnnotated
            } else {
                AnnotatedString(original.text)
            }
            TransformedText(display, OffsetMapping.Identity)
        }
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, extColors.cardBorder),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 240.dp)
                .padding(16.dp),
        ) {
            if (fieldValue.text.isEmpty()) {
                Text(
                    text = "Write your rich note here (supports Malayalam, English, emojis, headings, lists & highlights)…",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                )
            }
            val baseFontFamily = when (document.defaultFontFamily) {
                RichFontFamily.SANS_SERIF -> androidx.compose.ui.text.font.FontFamily.SansSerif
                RichFontFamily.SERIF -> androidx.compose.ui.text.font.FontFamily.Serif
                RichFontFamily.MONOSPACE -> androidx.compose.ui.text.font.FontFamily.Monospace
            }
            BasicTextField(
                value = fieldValue,
                onValueChange = onValueChange,
                textStyle = TextStyle(
                    color = defaultTextColor,
                    fontFamily = baseFontFamily,
                    fontSize = document.defaultFontSizeSp.sp,
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                visualTransformation = visualTransformation,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 210.dp)
                    .testTag("rich_note_body_input"),
            )
        }
    }
}
