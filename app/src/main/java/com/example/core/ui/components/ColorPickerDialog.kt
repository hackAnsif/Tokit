package com.example.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OmniColorPickerDialog(
    title: String,
    initialColorArgb: Int,
    presetColors: List<Int>,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit,
    allowClearOption: Boolean = false,
    onClearColor: (() -> Unit)? = null,
) {
    var selectedArgb by remember(initialColorArgb) { mutableIntStateOf(initialColorArgb) }
    var hexInput by remember(initialColorArgb) {
        mutableStateOf(String.format("#%06X", initialColorArgb and 0xFFFFFF))
    }

    val red = (selectedArgb shr 16) and 0xFF
    val green = (selectedArgb shr 8) and 0xFF
    val blue = selectedArgb and 0xFF

    fun updateRgb(r: Int, g: Int, b: Int) {
        val next = (0xFF shl 24) or ((r and 0xFF) shl 16) or ((g and 0xFF) shl 8) or (b and 0xFF)
        selectedArgb = next
        hexInput = String.format("#%06X", next and 0xFFFFFF)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    presetColors.forEach { argb ->
                        val color = Color(argb)
                        val isSelected = (argb and 0xFFFFFF) == (selectedArgb and 0xFFFFFF)
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(color)
                                .border(
                                    width = if (isSelected) 2.5.dp else 1.dp,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Gray.copy(alpha = 0.4f),
                                    shape = CircleShape,
                                )
                                .clickable {
                                    selectedArgb = (0xFF shl 24) or (argb and 0xFFFFFF)
                                    hexInput = String.format("#%06X", argb and 0xFFFFFF)
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = "Selected color",
                                    tint = if (color.luminance() > 0.5f) Color.Black else Color.White,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Surface(
                        modifier = Modifier.size(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = Color(selectedArgb),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    ) {}
                    OutlinedTextField(
                        value = hexInput,
                        onValueChange = { raw ->
                            hexInput = raw
                            val cleaned = raw.trim().removePrefix("#")
                            if (cleaned.length == 6) {
                                cleaned.toIntOrNull(16)?.let { rgb ->
                                    selectedArgb = (0xFF shl 24) or rgb
                                }
                            }
                        },
                        label = { Text("Hex (#RRGGBB)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Red: $red", style = MaterialTheme.typography.labelSmall)
                    Slider(
                        value = red.toFloat(),
                        onValueChange = { updateRgb(it.roundToInt(), green, blue) },
                        valueRange = 0f..255f,
                        colors = SliderDefaults.colors(thumbColor = Color(0xFFDC2626), activeTrackColor = Color(0xFFDC2626)),
                    )
                    Text("Green: $green", style = MaterialTheme.typography.labelSmall)
                    Slider(
                        value = green.toFloat(),
                        onValueChange = { updateRgb(red, it.roundToInt(), blue) },
                        valueRange = 0f..255f,
                        colors = SliderDefaults.colors(thumbColor = Color(0xFF16A34A), activeTrackColor = Color(0xFF16A34A)),
                    )
                    Text("Blue: $blue", style = MaterialTheme.typography.labelSmall)
                    Slider(
                        value = blue.toFloat(),
                        onValueChange = { updateRgb(red, green, it.roundToInt()) },
                        valueRange = 0f..255f,
                        colors = SliderDefaults.colors(thumbColor = Color(0xFF2563EB), activeTrackColor = Color(0xFF2563EB)),
                    )
                }
            }
        },
        dismissButton = {
            Row {
                if (allowClearOption && onClearColor != null) {
                    TextButton(onClick = {
                        onClearColor()
                        onDismiss()
                    }) {
                        Text("None")
                    }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onConfirm(selectedArgb)
                onDismiss()
            }) {
                Text("Apply")
            }
        },
    )
}
