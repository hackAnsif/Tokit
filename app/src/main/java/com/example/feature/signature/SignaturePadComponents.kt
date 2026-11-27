package com.example.feature.signature

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.core.ui.components.OmniColorPickerDialog
import com.example.ui.theme.LocalOmniKitColors
import kotlin.math.ceil

val signatureInkPresets = listOf(
    0xFF122A76.toInt(), // Deep Ink Blue
    0xFF111827.toInt(), // Jet Black
    0xFF2563EB.toInt(), // Royal Blue
    0xFFDC2626.toInt(), // Crimson Red
    0xFF059669.toInt(), // Emerald Ink
    0xFF6D28D9.toInt(), // Violet Ink
)

@Stable
class SignaturePadController(
    initialColorArgb: Int = signatureInkPresets.first(),
    initialStrokeWidth: Float = 6f,
    initialTransparentPreview: Boolean = true,
) {
    val strokes = mutableStateListOf<SignatureStroke>()
    private val redoStack = mutableStateListOf<SignatureStroke>()
    var activeStroke by mutableStateOf<SignatureStroke?>(null)
        private set

    var penColorArgb by mutableIntStateOf(initialColorArgb)
    var strokeWidth by mutableFloatStateOf(initialStrokeWidth)
    var transparentPreview by mutableStateOf(initialTransparentPreview)

    val canUndo: Boolean get() = strokes.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()
    val hasContent: Boolean get() = strokes.isNotEmpty() || activeStroke != null

    fun startStroke(nx: Float, ny: Float) {
        redoStack.clear()
        activeStroke = SignatureStroke(
            points = listOf(SignaturePoint(nx.coerceIn(0f, 1f), ny.coerceIn(0f, 1f))),
            colorArgb = penColorArgb,
            strokeWidth = strokeWidth,
        )
    }

    fun appendPoint(nx: Float, ny: Float) {
        val cur = activeStroke ?: return
        val clampedX = nx.coerceIn(0f, 1f)
        val clampedY = ny.coerceIn(0f, 1f)
        val last = cur.points.lastOrNull()
        if (last != null && kotlin.math.abs(last.x - clampedX) < 0.0015f && kotlin.math.abs(last.y - clampedY) < 0.0015f) {
            return
        }
        activeStroke = cur.copy(points = cur.points + SignaturePoint(clampedX, clampedY))
    }

    fun finishStroke() {
        val cur = activeStroke ?: return
        if (cur.points.isNotEmpty()) {
            strokes.add(cur)
        }
        activeStroke = null
    }

    fun undo() {
        if (strokes.isEmpty()) return
        val removed = strokes.removeAt(strokes.lastIndex)
        redoStack.add(removed)
    }

    fun redo() {
        if (redoStack.isEmpty()) return
        val restored = redoStack.removeAt(redoStack.lastIndex)
        strokes.add(restored)
    }

    fun clear() {
        strokes.clear()
        redoStack.clear()
        activeStroke = null
    }

    fun loadStrokes(saved: List<SignatureStroke>) {
        strokes.clear()
        redoStack.clear()
        activeStroke = null
        strokes.addAll(saved)
    }
}

@Composable
fun rememberSignaturePadController(
    initialColorArgb: Int = signatureInkPresets.first(),
    initialStrokeWidth: Float = 6f,
    initialTransparentPreview: Boolean = true,
): SignaturePadController = remember {
    SignaturePadController(
        initialColorArgb = initialColorArgb,
        initialStrokeWidth = initialStrokeWidth,
        initialTransparentPreview = initialTransparentPreview,
    )
}

@Composable
fun SignatureDrawingPad(
    controller: SignaturePadController,
    modifier: Modifier = Modifier,
    padHeight: Dp = 210.dp,
    showBackgroundToggle: Boolean = true,
) {
    val extColors = LocalOmniKitColors.current
    var showCustomColorDialog by remember { mutableStateOf(false) }

    if (showCustomColorDialog) {
        OmniColorPickerDialog(
            title = "Signature Pen Color",
            initialColorArgb = controller.penColorArgb,
            presetColors = signatureInkPresets,
            onConfirm = { controller.penColorArgb = it },
            onDismiss = { showCustomColorDialog = false },
        )
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Canvas Surface
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(padHeight),
            shape = RoundedCornerShape(18.dp),
            color = Color.White,
            border = BorderStroke(1.2.dp, extColors.cardBorder),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("signature_canvas")
                        .pointerInput(controller) {
                            detectDragGestures(
                                onDragStart = { start ->
                                    val w = size.width.toFloat().coerceAtLeast(1f)
                                    val h = size.height.toFloat().coerceAtLeast(1f)
                                    controller.startStroke(start.x / w, start.y / h)
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    val w = size.width.toFloat().coerceAtLeast(1f)
                                    val h = size.height.toFloat().coerceAtLeast(1f)
                                    controller.appendPoint(change.position.x / w, change.position.y / h)
                                },
                                onDragEnd = { controller.finishStroke() },
                                onDragCancel = { controller.finishStroke() },
                            )
                        },
                ) {
                    if (controller.transparentPreview) {
                        val cell = 14.dp.toPx()
                        val cols = ceil(size.width / cell).toInt()
                        val rows = ceil(size.height / cell).toInt()
                        val light = Color(0xFFFAFAFC)
                        val dark = Color(0xFFE6E8EE)
                        drawRect(color = light)
                        for (r in 0 until rows) {
                            for (c in 0 until cols) {
                                if ((r + c) % 2 == 1) {
                                    drawRect(
                                        color = dark,
                                        topLeft = Offset(c * cell, r * cell),
                                        size = Size(cell, cell),
                                    )
                                }
                            }
                        }
                    } else {
                        drawRect(color = Color.White)
                    }

                    // Baseline guide
                    val baselineY = size.height * 0.78f
                    drawLine(
                        color = Color(0xFFCBD5E1),
                        start = Offset(24.dp.toPx(), baselineY),
                        end = Offset(size.width - 24.dp.toPx(), baselineY),
                        strokeWidth = 1.5f,
                    )

                    val scaleFactor = size.height / 360f
                    val allStrokes = buildList {
                        addAll(controller.strokes)
                        controller.activeStroke?.let { add(it) }
                    }

                    allStrokes.forEach { stroke ->
                        val pts = stroke.points
                        if (pts.isEmpty()) return@forEach
                        val strokePx = (stroke.strokeWidth * scaleFactor).coerceAtLeast(2f)
                        val color = Color(stroke.colorArgb)
                        if (pts.size == 1) {
                            drawCircle(
                                color = color,
                                radius = strokePx / 2f,
                                center = Offset(pts[0].x * size.width, pts[0].y * size.height),
                            )
                        } else {
                            val path = Path().apply {
                                val fx = pts[0].x * size.width
                                val fy = pts[0].y * size.height
                                moveTo(fx, fy)
                                for (i in 1 until pts.size) {
                                    val px = pts[i - 1].x * size.width
                                    val py = pts[i - 1].y * size.height
                                    val cx = pts[i].x * size.width
                                    val cy = pts[i].y * size.height
                                    quadraticTo(px, py, (px + cx) / 2f, (py + cy) / 2f)
                                }
                                val last = pts.last()
                                lineTo(last.x * size.width, last.y * size.height)
                            }
                            drawPath(
                                path = path,
                                color = color,
                                style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round),
                            )
                        }
                    }
                }

                if (!controller.hasContent) {
                    Text(
                        text = "Sign smoothly with your finger",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF64748B),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 12.dp),
                    )
                }
            }
        }

        // Action & Background Controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { controller.undo() },
                    enabled = controller.canUndo,
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("signature_undo"),
                ) {
                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo stroke")
                }
                IconButton(
                    onClick = { controller.redo() },
                    enabled = controller.canRedo,
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("signature_redo"),
                ) {
                    Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo stroke")
                }
                IconButton(
                    onClick = { controller.clear() },
                    enabled = controller.hasContent,
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("signature_clear"),
                ) {
                    Icon(Icons.Filled.ClearAll, contentDescription = "Clear signature")
                }
            }

            if (showBackgroundToggle) {
                FilterChip(
                    selected = controller.transparentPreview,
                    onClick = { controller.transparentPreview = !controller.transparentPreview },
                    leadingIcon = {
                        Icon(
                            Icons.Filled.GridOn,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    label = {
                        Text(if (controller.transparentPreview) "Transparent" else "White")
                    },
                )
            }
        }

        // Color Palette & Thickness Slider
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, extColors.cardBorder),
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Pen Color", style = MaterialTheme.typography.labelLarge)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        signatureInkPresets.forEach { argb ->
                            val selected = (controller.penColorArgb and 0xFFFFFF) == (argb and 0xFFFFFF)
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(Color(argb))
                                    .border(
                                        width = if (selected) 2.5.dp else 1.dp,
                                        color = if (selected) MaterialTheme.colorScheme.primary else Color.Gray.copy(alpha = 0.4f),
                                        shape = CircleShape,
                                    )
                                    .clickable { controller.penColorArgb = argb },
                            )
                        }
                        IconButton(
                            onClick = { showCustomColorDialog = true },
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                Icons.Filled.ColorLens,
                                contentDescription = "Custom pen color",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Thickness", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.width(12.dp))
                    Slider(
                        value = controller.strokeWidth,
                        onValueChange = { controller.strokeWidth = it },
                        valueRange = 2f..18f,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "${controller.strokeWidth.toInt()}pt",
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }
    }
}
