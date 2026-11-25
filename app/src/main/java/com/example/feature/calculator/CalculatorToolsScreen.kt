package com.example.feature.calculator

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalOmniKitColors
import com.example.ui.theme.MonoFontFamily
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

private enum class CalcTab(val label: String) {
    CALCULATOR("Calculator"),
    CONVERTER("Unit Converter"),
    DATES("Date Diff"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalculatorToolsScreen(
    toolId: String,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    val initialTab = when (toolId) {
        "unit_converter" -> CalcTab.CONVERTER
        "date_calculator" -> CalcTab.DATES
        else -> CalcTab.CALCULATOR
    }
    var activeTab by remember(toolId) { mutableStateOf(initialTab) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(activeTab.label, style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.minimumInteractiveComponentSize()) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = onToggleFavorite, modifier = Modifier.minimumInteractiveComponentSize()) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                            contentDescription = "Toggle favorite",
                            tint = if (isFavorite) Color(0xFFF59E0B) else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CalcTab.entries.forEach { tab ->
                    FilterChip(
                        selected = activeTab == tab,
                        onClick = { activeTab = tab },
                        label = { Text(tab.label) },
                    )
                }
            }

            when (activeTab) {
                CalcTab.CALCULATOR -> ArithmeticCalculatorView()
                CalcTab.CONVERTER -> UnitConverterView()
                CalcTab.DATES -> DateCalculatorView()
            }
        }
    }
}

@Composable
private fun ArithmeticCalculatorView() {
    val extColors = LocalOmniKitColors.current
    var expression by remember { mutableStateOf("") }
    var evaluatedText by remember { mutableStateOf("0") }
    var errorText by remember { mutableStateOf<String?>(null) }

    val livePreview = remember(expression) {
        if (expression.isBlank()) ""
        else CalculatorEngine.evaluateExpression(expression).fold(
            onSuccess = { CalculatorEngine.formatBigDecimal(it) },
            onFailure = { "" },
        )
    }

    fun appendToken(token: String) {
        errorText = null
        expression += token
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, extColors.cardBorder),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = expression.ifEmpty { "0" },
                style = MaterialTheme.typography.headlineMedium.copy(fontFamily = MonoFontFamily),
                textAlign = TextAlign.End,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = errorText ?: if (livePreview.isNotEmpty() && expression.isNotEmpty()) "= $livePreview" else evaluatedText,
                style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily),
                color = if (errorText != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            )
        }
    }

    val rows = listOf(
        listOf("C", "(", ")", "÷"),
        listOf("7", "8", "9", "×"),
        listOf("4", "5", "6", "-"),
        listOf("1", "2", "3", "+"),
        listOf("%", "0", ".", "="),
    )

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            OutlinedButton(
                onClick = {
                    if (expression.isNotEmpty()) expression = expression.dropLast(1)
                    errorText = null
                },
                shape = RoundedCornerShape(12.dp),
            ) {
                Icon(Icons.AutoMirrored.Filled.Backspace, contentDescription = "Backspace")
                Spacer(Modifier.width(6.dp))
                Text("Backspace")
            }
        }
        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                row.forEach { key ->
                    val isEquals = key == "="
                    val isOp = key in listOf("+", "-", "×", "÷", "%", "(", ")")
                    val isClear = key == "C"
                    val onClick: () -> Unit = {
                        when (key) {
                            "C" -> {
                                expression = ""
                                evaluatedText = "0"
                                errorText = null
                            }
                            "=" -> {
                                CalculatorEngine.evaluateExpression(expression).fold(
                                    onSuccess = {
                                        val formatted = CalculatorEngine.formatBigDecimal(it)
                                        evaluatedText = formatted
                                        expression = formatted
                                        errorText = null
                                    },
                                    onFailure = { err ->
                                        errorText = err.message ?: "Invalid expression"
                                    },
                                )
                            }
                            else -> appendToken(key)
                        }
                    }

                    if (isEquals) {
                        Button(
                            onClick = onClick,
                            modifier = Modifier.weight(1f).height(58.dp),
                            shape = RoundedCornerShape(16.dp),
                        ) {
                            Text(key, style = MaterialTheme.typography.titleLarge)
                        }
                    } else {
                        FilledTonalButton(
                            onClick = onClick,
                            modifier = Modifier.weight(1f).height(58.dp),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = when {
                                    isClear -> MaterialTheme.colorScheme.errorContainer
                                    isOp -> MaterialTheme.colorScheme.primaryContainer
                                    else -> MaterialTheme.colorScheme.surfaceVariant
                                },
                                contentColor = when {
                                    isClear -> MaterialTheme.colorScheme.onErrorContainer
                                    isOp -> MaterialTheme.colorScheme.onPrimaryContainer
                                    else -> MaterialTheme.colorScheme.onSurface
                                },
                            ),
                        ) {
                            Text(key, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UnitConverterView() {
    val extColors = LocalOmniKitColors.current
    var category by remember { mutableStateOf(ConverterCategory.LENGTH) }
    val units = remember(category) { CalculatorEngine.unitsFor(category) }
    var fromIndex by remember(category) { mutableIntStateOf(0) }
    var toIndex by remember(category) { mutableIntStateOf(if (units.size > 2) 2 else 1) }
    var inputText by remember { mutableStateOf("1") }

    val fromUnit = units.getOrElse(fromIndex) { units.first() }
    val toUnit = units.getOrElse(toIndex) { units.last() }
    val numericInput = inputText.toDoubleOrNull()
    val converted = numericInput?.let {
        CalculatorEngine.formatNumber(CalculatorEngine.convert(category, it, fromUnit, toUnit))
    }

    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ConverterCategory.entries.forEach { cat ->
            FilterChip(
                selected = category == cat,
                onClick = { category = cat },
                label = { Text(cat.label) },
            )
        }
    }

    OutlinedTextField(
        value = inputText,
        onValueChange = { inputText = it },
        label = { Text("Value (${fromUnit.symbol})") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, extColors.cardBorder),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("From: ${fromUnit.label}", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                units.forEachIndexed { idx, u ->
                    FilterChip(selected = idx == fromIndex, onClick = { fromIndex = idx }, label = { Text(u.symbol) })
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                IconButton(onClick = { val tmp = fromIndex; fromIndex = toIndex; toIndex = tmp }) {
                    Icon(Icons.Filled.SwapVert, contentDescription = "Swap units")
                }
            }
            Text("To: ${toUnit.label}", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                units.forEachIndexed { idx, u ->
                    FilterChip(selected = idx == toIndex, onClick = { toIndex = idx }, label = { Text(u.symbol) })
                }
            }
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Converted Result", style = MaterialTheme.typography.labelMedium)
            Text(
                text = if (converted != null) "$converted ${toUnit.symbol}" else "Enter a valid number",
                style = MaterialTheme.typography.headlineMedium.copy(fontFamily = MonoFontFamily),
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateCalculatorView() {
    val extColors = LocalOmniKitColors.current
    var startDate by remember { mutableStateOf(LocalDate.now()) }
    var endDate by remember { mutableStateOf(LocalDate.now().plusDays(30)) }
    var pickingStart by remember { mutableStateOf<Boolean?>(null) }

    val formatter = remember { DateTimeFormatter.ofPattern("dd MMM yyyy") }
    val diff = remember(startDate, endDate) { CalculatorEngine.dateDifference(startDate, endDate) }

    pickingStart?.let { isStart ->
        val initialMillis = (if (isStart) startDate else endDate)
            .atStartOfDay(ZoneOffset.UTC)
            .toInstant()
            .toEpochMilli()
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { pickingStart = null },
            confirmButton = {
                TextButton(onClick = {
                    val millis = pickerState.selectedDateMillis
                    if (millis != null) {
                        val picked = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                        if (isStart) startDate = picked else endDate = picked
                    }
                    pickingStart = null
                }) { Text("Select") }
            },
            dismissButton = {
                TextButton(onClick = { pickingStart = null }) { Text("Cancel") }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedButton(
            onClick = { pickingStart = true },
            modifier = Modifier.weight(1f).height(56.dp),
            shape = RoundedCornerShape(14.dp),
        ) {
            Icon(Icons.Filled.DateRange, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Column {
                Text("Start", style = MaterialTheme.typography.labelSmall)
                Text(startDate.format(formatter), style = MaterialTheme.typography.labelLarge)
            }
        }
        OutlinedButton(
            onClick = { pickingStart = false },
            modifier = Modifier.weight(1f).height(56.dp),
            shape = RoundedCornerShape(14.dp),
        ) {
            Icon(Icons.Filled.DateRange, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Column {
                Text("End", style = MaterialTheme.typography.labelSmall)
                Text(endDate.format(formatter), style = MaterialTheme.typography.labelLarge)
            }
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, extColors.cardBorder),
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Difference Between Dates", style = MaterialTheme.typography.titleMedium)
            Text(
                text = "${diff.totalDays} day${if (diff.totalDays == 1L) "" else "s"}",
                style = MaterialTheme.typography.displaySmall.copy(fontFamily = MonoFontFamily),
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = "${diff.years} year(s), ${diff.months} month(s), ${diff.days} day(s)",
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                text = "${diff.totalWeeks} week(s) and ${diff.remainingDaysAfterWeeks} day(s)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
