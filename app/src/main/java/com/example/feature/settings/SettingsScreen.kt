package com.example.feature.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.SettingsBrightness
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.catalog.ToolCatalog
import com.example.core.data.repository.OutputFolderOption
import com.example.core.model.ThemeMode
import com.example.core.ui.components.formatReadableBytes
import com.example.ui.theme.LocalOmniKitColors

private enum class SettingsDialogType {
    OUTPUT_LOCATION,
    CONFIRM_CLEAR_HISTORY,
    APP_INFO,
    SUPPORTED_FORMATS,
    PRIVACY,
    LICENSES,
}

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val extColors = LocalOmniKitColors.current
    var activeDialog by remember { mutableStateOf<SettingsDialogType?>(null) }

    LaunchedEffect(Unit) {
        viewModel.refreshCacheSize()
    }

    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.consumeStatusMessage()
    }

    SettingsInfoDialogs(
        dialogType = activeDialog,
        currentOutput = state.outputFolder,
        onSelectOutput = {
            viewModel.setOutputFolder(it)
            activeDialog = null
        },
        onConfirmClearHistory = {
            viewModel.clearHistory()
            activeDialog = null
        },
        onDismiss = { activeDialog = null },
    )

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("settings_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = "settings_header") {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.nav_settings),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "Appearance, storage & offline privacy",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Appearance Section
        item(key = "appearance_card") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, extColors.cardBorder),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Palette,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = stringResource(R.string.settings_appearance_title),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }

                    val themeOptions = listOf(
                        Triple(ThemeMode.SYSTEM, "System", Icons.Filled.SettingsBrightness),
                        Triple(ThemeMode.LIGHT, "Light", Icons.Filled.LightMode),
                        Triple(ThemeMode.DARK, "Dark", Icons.Filled.DarkMode),
                    )

                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        themeOptions.forEachIndexed { index, (mode, label, icon) ->
                            SegmentedButton(
                                selected = state.themeMode == mode,
                                onClick = { viewModel.setThemeMode(mode) },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = themeOptions.size,
                                ),
                                icon = {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                },
                                modifier = Modifier.testTag("theme_option_${mode.storageKey}"),
                            ) {
                                Text(text = label, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        // Storage & Data Section
        item(key = "storage_card") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, extColors.cardBorder),
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.settings_storage_title),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
                    )
                    SettingsRow(
                        icon = Icons.Filled.Folder,
                        title = stringResource(R.string.settings_output_location),
                        subtitle = state.outputFolder.label,
                        onClick = { activeDialog = SettingsDialogType.OUTPUT_LOCATION },
                        testTag = "settings_output_location",
                    )
                    HorizontalDivider(color = extColors.cardBorder, modifier = Modifier.padding(horizontal = 16.dp))
                    SettingsRow(
                        icon = Icons.Filled.DeleteSweep,
                        title = stringResource(R.string.settings_clear_history),
                        subtitle = "Clear local operation and recent file logs",
                        onClick = { activeDialog = SettingsDialogType.CONFIRM_CLEAR_HISTORY },
                        testTag = "settings_clear_history",
                    )
                    HorizontalDivider(color = extColors.cardBorder, modifier = Modifier.padding(horizontal = 16.dp))
                    SettingsRow(
                        icon = Icons.Filled.CleaningServices,
                        title = stringResource(R.string.settings_clear_temp),
                        subtitle = "Cached temporary files: ${formatReadableBytes(state.tempCacheBytes)}",
                        onClick = { viewModel.clearTempFiles() },
                        testTag = "settings_clear_temp",
                    )
                }
            }
        }

        // About & Compliance Section
        item(key = "about_card") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, extColors.cardBorder),
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.settings_about_title),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
                    )
                    SettingsRow(
                        icon = Icons.Filled.Info,
                        title = stringResource(R.string.settings_app_info),
                        subtitle = "OMNIKIT v1.0 • Offline Everyday Toolbox",
                        onClick = { activeDialog = SettingsDialogType.APP_INFO },
                        testTag = "settings_app_info",
                    )
                    HorizontalDivider(color = extColors.cardBorder, modifier = Modifier.padding(horizontal = 16.dp))
                    SettingsRow(
                        icon = Icons.Filled.Description,
                        title = stringResource(R.string.settings_supported_formats),
                        subtitle = "Supported PDF, image, archive, media & text formats",
                        onClick = { activeDialog = SettingsDialogType.SUPPORTED_FORMATS },
                        testTag = "settings_supported_formats",
                    )
                    HorizontalDivider(color = extColors.cardBorder, modifier = Modifier.padding(horizontal = 16.dp))
                    SettingsRow(
                        icon = Icons.Filled.Lock,
                        title = stringResource(R.string.settings_privacy_info),
                        subtitle = "Zero network permissions • 100% on-device",
                        onClick = { activeDialog = SettingsDialogType.PRIVACY },
                        testTag = "settings_privacy_info",
                    )
                    HorizontalDivider(color = extColors.cardBorder, modifier = Modifier.padding(horizontal = 16.dp))
                    SettingsRow(
                        icon = Icons.Filled.Policy,
                        title = stringResource(R.string.settings_licenses),
                        subtitle = "AndroidX, Jetpack Compose & open-source notices",
                        onClick = { activeDialog = SettingsDialogType.LICENSES },
                        testTag = "settings_licenses",
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SettingsInfoDialogs(
    dialogType: SettingsDialogType?,
    currentOutput: OutputFolderOption,
    onSelectOutput: (OutputFolderOption) -> Unit,
    onConfirmClearHistory: () -> Unit,
    onDismiss: () -> Unit,
) {
    when (dialogType) {
        null -> Unit
        SettingsDialogType.OUTPUT_LOCATION -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text("Default output folder") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Choose the preferred MediaStore destination used when saving exported files (you can also pick any folder via the system file picker).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutputFolderOption.entries.forEach { option ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onSelectOutput(option) }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(
                                    selected = option == currentOutput,
                                    onClick = { onSelectOutput(option) },
                                )
                                Text(
                                    text = option.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = onDismiss) { Text("Close") }
                },
            )
        }

        SettingsDialogType.CONFIRM_CLEAR_HISTORY -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text("Clear processing history?") },
                text = {
                    Text("This removes recent file entries and operation history stored inside OMNIKIT. Original and exported files on your device remain untouched.")
                },
                confirmButton = {
                    TextButton(onClick = onConfirmClearHistory) {
                        Text("Clear", color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                },
            )
        }

        SettingsDialogType.APP_INFO -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text("OMNIKIT v1.0") },
                text = {
                    Text(
                        "OMNIKIT — Your Everyday Offline Toolbox.\n\n" +
                            "Built natively in Kotlin with Jetpack Compose & Material 3.\n" +
                            "• 9 focused utility modules\n" +
                            "• Zero advertisements\n" +
                            "• Zero accounts or cloud servers\n" +
                            "• Zero internet permissions",
                    )
                },
                confirmButton = {
                    TextButton(onClick = onDismiss) { Text("OK") }
                },
            )
        }

        SettingsDialogType.SUPPORTED_FORMATS -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text("Supported Formats") },
                text = {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        ToolCatalog.supportedFormats.forEach { group ->
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = group.moduleName,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                )
                                Text(
                                    text = group.formats,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = group.notes,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = onDismiss) { Text("Close") }
                },
            )
        }

        SettingsDialogType.PRIVACY -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text("Privacy & Offline Guarantee") },
                text = {
                    Text(
                        "OMNIKIT does not request the INTERNET permission and never connects to remote servers, analytics SDKs, or cloud storage.\n\n" +
                            "Every PDF, image, scan, ZIP archive, QR code, and text transformation runs exclusively on your phone's CPU and memory. Your files stay in your control via Android's Storage Access Framework and Photo Picker.",
                    )
                },
                confirmButton = {
                    TextButton(onClick = onDismiss) { Text("Got it") }
                },
            )
        }

        SettingsDialogType.LICENSES -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text("Open-Source Licenses") },
                text = {
                    Text(
                        "• AndroidX Core, CameraX, DocumentFile, ExifInterface, Lifecycle, Navigation, Room, DataStore (Apache 2.0)\n" +
                            "• Jetpack Compose & Material 3 (Apache 2.0)\n" +
                            "• Kotlin Coroutines (Apache 2.0)\n" +
                            "• Apache PDFBox-Android (Apache 2.0)\n" +
                            "• ZXing Core (Apache 2.0)\n" +
                            "• Plus Jakarta Sans, Inter & JetBrains Mono fonts (SIL Open Font License 1.1)",
                    )
                },
                confirmButton = {
                    TextButton(onClick = onDismiss) { Text("Close") }
                },
            )
        }
    }
}
