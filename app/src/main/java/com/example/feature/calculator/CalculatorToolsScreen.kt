package com.example.feature.calculator

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.History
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalOmniKitColors
import com.example.ui.theme.MonoFontFamily
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

private enum class CalcTab(val label: String) {
    CALCULATOR("Standard"),
    SCIENTIFIC("Scientific"),
    CONVERTER("Unit Converter"),
    DATES("Date Diff"),
}

private data class SciHistoryItem(
    val expression: String,
    val result: String,
    val angleMode: AngleMode,
)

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
        "calc_scientific" -> CalcTab.SCIENTIFIC
        "unit_converter" -> CalcTab.CONVERTER
        "date_calculator" -> CalcTab.DATES
        else -> CalcTab.CALCULATOR
    }
    var activeTab by remember(toolId) { mutableStateOf(initialTab) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        when (activeTab) {
                            CalcTab.CALCULATOR -> "Calculator"
                            CalcTab.SCIENTIFIC -> "Scientific Calculator"
                            CalcTab.CONVERTER -> "Unit Converter"
                            CalcTab.DATES -> "Date Calculator"
                        },
                        style = MaterialTheme.typography.titleLarge,
                    )
                },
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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CalcTab.entries.forEach { tab ->
                    FilterChip(
                        selected = activeTab == tab,
                        onClick = { activeTab = tab },
                        label = { Text(tab.label) },
                        modifier = Modifier.testTag("calc_tab_${tab.name.lowercase()}"),
                    )
                }
            }

            when (activeTab) {
                CalcTab.CALCULATOR -> ArithmeticCalculatorView()
                CalcTab.SCIENTIFIC -> ScientificCalculatorView()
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

@Composable
private fun ScientificCalculatorView() {
    val context = LocalContext.current
    val extColors = LocalOmniKitColors.current
    var expression by remember { mutableStateOf("") }
    var evaluatedText by remember { mutableStateOf("0") }
    var errorText by remember { mutableStateOf<String?>(null) }
    var angleMode by remember { mutableStateOf(AngleMode.DEG) }
    var memoryValue by remember { mutableStateOf(0.0) }
    var hasMemory by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    val history = remember { mutableStateListOf<SciHistoryItem>() }

    val livePreview = remember(expression, angleMode) {
        if (expression.isBlank()) {
            ""
        } else {
            CalculatorEngine.evaluateScientific(expression, angleMode).fold(
                onSuccess = { CalculatorEngine.formatScientificResult(it) },
                onFailure = { "" },
            )
        }
    }

    fun currentNumericValue(): Double? {
        if (expression.isNotBlank()) {
            val res = CalculatorEngine.evaluateScientific(expression, angleMode).getOrNull()
            if (res != null) return res
        }
        return evaluatedText.toDoubleOrNull()
    }

    fun evaluateNow() {
        if (expression.isBlank()) return
        CalculatorEngine.evaluateScientific(expression, angleMode).fold(
            onSuccess = { value ->
                val formatted = CalculatorEngine.formatScientificResult(value)
                history.add(0, SciHistoryItem(expression, formatted, angleMode))
                if (history.size > 30) history.removeAt(history.lastIndex)
                evaluatedText = formatted
                expression = formatted
                errorText = null
            },
            onFailure = { err ->
                errorText = err.message ?: "Invalid scientific expression"
            },
        )
    }

    fun appendToken(token: String) {
        errorText = null
        expression += token
    }

    fun applyUnaryWrapper(prefix: String, suffix: String = ")") {
        errorText = null
        expression = if (expression.isEmpty()) {
            prefix
        } else {
            "$prefix$expression$suffix"
        }
    }

    // Status + Display Card
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, extColors.cardBorder),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilterChip(
                        selected = true,
                        onClick = {
                            angleMode = if (angleMode == AngleMode.DEG) AngleMode.RAD else AngleMode.DEG
                        },
                        label = { Text(angleMode.label, fontWeight = FontWeight.Bold) },
                        modifier = Modifier.testTag("sci_angle_toggle"),
                    )
                    if (hasMemory) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                        ) {
                            Text(
                                text = "M = ${CalculatorEngine.formatScientificResult(memoryValue)}",
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { showHistory = !showHistory },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("sci_history_toggle"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.History,
                            contentDescription = "Calculation history",
                            tint = if (showHistory) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(
                        onClick = {
                            val toCopy = when {
                                livePreview.isNotEmpty() -> livePreview
                                evaluatedText.isNotEmpty() -> evaluatedText
                                else -> expression
                            }
                            if (toCopy.isNotEmpty()) {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("OMNIKIT Result", toCopy))
                                Toast.makeText(context, "Copied $toCopy", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("sci_copy_result"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ContentCopy,
                            contentDescription = "Copy result",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Text(
                text = expression.ifEmpty { "0" },
                style = MaterialTheme.typography.headlineSmall.copy(fontFamily = MonoFontFamily),
                textAlign = TextAlign.End,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.fillMaxWidth().testTag("sci_expression_display"),
            )
            Text(
                text = errorText ?: if (livePreview.isNotEmpty() && expression.isNotEmpty()) "= $livePreview" else evaluatedText,
                style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily),
                textAlign = TextAlign.End,
                color = if (errorText != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                modifier = Modifier.fillMaxWidth().testTag("sci_result_display"),
            )
        }
    }

    if (showHistory) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, extColors.cardBorder),
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Scientific History (${history.size})", style = MaterialTheme.typography.titleSmall)
                    if (history.isNotEmpty()) {
                        TextButton(onClick = { history.clear() }) { Text("Clear") }
                    }
                }
                if (history.isEmpty()) {
                    Text(
                        "Evaluate an expression to store it here for reuse.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    history.take(10).forEach { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    expression = item.expression
                                    evaluatedText = item.result
                                    angleMode = item.angleMode
                                    errorText = null
                                }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${item.expression} (${item.angleMode.label})",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "= ${item.result}",
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            TextButton(onClick = {
                                expression += item.result
                                errorText = null
                            }) {
                                Text("Insert")
                            }
                        }
                    }
                }
            }
        }
    }

    // Memory Row
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        listOf("MC", "MR", "M+", "M-", "MS").forEach { memKey ->
            OutlinedButton(
                onClick = {
                    when (memKey) {
                        "MC" -> {
                            memoryValue = 0.0
                            hasMemory = false
                        }
                        "MR" -> {
                            if (hasMemory) {
                                appendToken(CalculatorEngine.formatScientificResult(memoryValue))
                            }
                        }
                        "M+" -> {
                            currentNumericValue()?.let {
                                memoryValue += it
                                hasMemory = true
                            }
                        }
                        "M-" -> {
                            currentNumericValue()?.let {
                                memoryValue -= it
                                hasMemory = true
                            }
                        }
                        "MS" -> {
                            currentNumericValue()?.let {
                                memoryValue = it
                                hasMemory = true
                            }
                        }
                    }
                },
                enabled = memKey != "MR" || hasMemory,
                modifier = Modifier.weight(1f).height(48.dp),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 4.dp),
            ) {
                Text(memKey, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }

    // Scientific Function Rows (5-column compact grid)
    val sciRows = listOf(
        listOf("sin", "cos", "tan", "ln", "log₁₀"),
        listOf("sin⁻¹", "cos⁻¹", "tan⁻¹", "eˣ", "10ˣ"),
        listOf("sinh", "cosh", "tanh", "xʸ", "mod"),
        listOf("√", "∛", "x²", "x³", "1/x"),
        listOf("π", "e", "x!", "abs", "E"),
    )

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        sciRows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                row.forEach { label ->
                    FilledTonalButton(
                        onClick = {
                            when (label) {
                                "sin" -> appendToken("sin(")
                                "cos" -> appendToken("cos(")
                                "tan" -> appendToken("tan(")
                                "ln" -> appendToken("ln(")
                                "log₁₀" -> appendToken("log10(")
                                "sin⁻¹" -> appendToken("asin(")
                                "cos⁻¹" -> appendToken("acos(")
                                "tan⁻¹" -> appendToken("atan(")
                                "eˣ" -> appendToken("exp(")
                                "10ˣ" -> appendToken("10^(")
                                "sinh" -> appendToken("sinh(")
                                "cosh" -> appendToken("cosh(")
                                "tanh" -> appendToken("tanh(")
                                "xʸ" -> appendToken("^")
                                "mod" -> appendToken(" mod ")
                                "√" -> appendToken("√(")
                                "∛" -> appendToken("∛(")
                                "x²" -> appendToken("²")
                                "x³" -> appendToken("³")
                                "1/x" -> applyUnaryWrapper("1/(")
                                "π" -> appendToken("π")
                                "e" -> appendToken("e")
                                "x!" -> appendToken("!")
                                "abs" -> appendToken("abs(")
                                "E" -> appendToken("E")
                            }
                        },
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 2.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        ),
                    ) {
                        Text(label, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                    }
                }
            }
        }
    }

    // Core Numeric & Operator Keypad
    val numRows = listOf(
        listOf("AC", "(", ")", "⌫", "÷"),
        listOf("7", "8", "9", "%", "×"),
        listOf("4", "5", "6", "±", "-"),
        listOf("1", "2", "3", "00", "+"),
        listOf("0", ".", "="),
    )

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        numRows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                row.forEach { key ->
                    val weight = if (key == "=") 3f else 1f
                    val isEquals = key == "="
                    val isClear = key == "AC"
                    val isOp = key in listOf("÷", "×", "-", "+", "%", "(", ")", "⌫", "±")

                    val onClick: () -> Unit = {
                        when (key) {
                            "AC" -> {
                                expression = ""
                                evaluatedText = "0"
                                errorText = null
                            }
                            "⌫" -> {
                                if (expression.isNotEmpty()) {
                                    expression = expression.dropLast(1)
                                }
                                errorText = null
                            }
                            "±" -> {
                                expression = if (expression.startsWith("-(") && expression.endsWith(")")) {
                                    expression.drop(2).dropLast(1)
                                } else if (expression.startsWith("-")) {
                                    expression.drop(1)
                                } else if (expression.isEmpty()) {
                                    "-"
                                } else {
                                    "-($expression)"
                                }
                                errorText = null
                            }
                            "=" -> evaluateNow()
                            else -> appendToken(key)
                        }
                    }

                    if (isEquals) {
                        Button(
                            onClick = onClick,
                            modifier = Modifier.weight(weight).height(52.dp).testTag("sci_equals"),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Text("=", style = MaterialTheme.typography.titleLarge)
                        }
                    } else {
                        FilledTonalButton(
                            onClick = onClick,
                            modifier = Modifier.weight(1f).height(52.dp),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 4.dp),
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
                            Text(
                                key,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 1,
                            )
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
