package com.example.feature.organizer

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.AddAlert
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.data.local.ReminderEntity
import com.example.feature.organizer.reminders.ReminderNotificationHelper
import com.example.ui.theme.LocalOmniKitColors
import java.text.DateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Date

@Composable
fun RemindersSection(
    viewModel: OrganizerViewModel,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val reminders by viewModel.reminders.collectAsStateWithLifecycle()
    val extColors = LocalOmniKitColors.current

    var hasNotifPerm by remember {
        mutableStateOf(ReminderNotificationHelper.hasNotificationPermission(context))
    }
    var permissionDeniedNote by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasNotifPerm = granted
        permissionDeniedNote = !granted
    }

    var editingReminder by remember { mutableStateOf<ReminderEntity?>(null) }
    var showReminderDialog by remember { mutableStateOf(false) }

    if (showReminderDialog) {
        ReminderEditorDialog(
            existing = editingReminder,
            onSave = { title, desc, triggerAt ->
                viewModel.saveReminder(editingReminder, title, desc, triggerAt)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPerm) {
                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                showReminderDialog = false
                editingReminder = null
            },
            onDismiss = {
                showReminderDialog = false
                editingReminder = null
            },
        )
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (!hasNotifPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Filled.NotificationsOff, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (permissionDeniedNote) {
                                "Notification permission denied — reminders still save safely offline, but alerts won't pop up until enabled."
                            } else {
                                "Allow notifications so scheduled offline reminders can alert you."
                            },
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    TextButton(onClick = { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }) {
                        Text("Allow")
                    }
                }
            }
        }

        Button(
            onClick = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPerm) {
                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                editingReminder = null
                showReminderDialog = true
            },
            modifier = Modifier.fillMaxWidth().testTag("reminder_add_btn"),
            shape = RoundedCornerShape(14.dp),
        ) {
            Icon(Icons.Filled.AddAlert, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Schedule Offline Reminder")
        }

        if (reminders.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, extColors.cardBorder),
            ) {
                Text(
                    "No reminders scheduled yet. Reminders are stored locally and restored automatically after reboot.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
        } else {
            reminders.forEach { reminder ->
                val dateTimeLabel = remember(reminder.triggerAtMillis) {
                    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                        .format(Date(reminder.triggerAtMillis))
                }
                val isPast = reminder.triggerAtMillis <= System.currentTimeMillis()
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable {
                            editingReminder = reminder
                            showReminderDialog = true
                        },
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, extColors.cardBorder),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(reminder.title, style = MaterialTheme.typography.titleSmall)
                            if (reminder.description.isNotBlank()) {
                                Text(
                                    reminder.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                text = buildString {
                                    append(dateTimeLabel)
                                    if (reminder.isDismissed) append(" • Dismissed")
                                    else if (!reminder.isEnabled && isPast) append(" • Triggered")
                                    else if (!reminder.isEnabled) append(" • Paused")
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (reminder.isEnabled && !isPast) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Medium,
                            )
                        }

                        Switch(
                            checked = reminder.isEnabled,
                            onCheckedChange = { viewModel.toggleReminder(reminder) },
                        )
                        IconButton(
                            onClick = { viewModel.deleteReminder(reminder) },
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete reminder", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReminderEditorDialog(
    existing: ReminderEntity?,
    onSave: (title: String, desc: String, triggerAtMillis: Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val defaultZdt = remember(existing) {
        val baseMillis = existing?.triggerAtMillis ?: (System.currentTimeMillis() + 30 * 60 * 1000L)
        Instant.ofEpochMilli(baseMillis).atZone(ZoneId.systemDefault()).toLocalDateTime()
    }
    var title by remember(existing) { mutableStateOf(existing?.title.orEmpty()) }
    var desc by remember(existing) { mutableStateOf(existing?.description.orEmpty()) }
    var pickedDate by remember(existing) { mutableStateOf(defaultZdt.toLocalDate()) }
    var pickedHour by remember(existing) { mutableIntStateOf(defaultZdt.hour) }
    var pickedMinute by remember(existing) { mutableIntStateOf(defaultZdt.minute) }

    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    if (showDatePicker) {
        val initUtc = pickedDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val state = rememberDatePickerState(initialSelectedDateMillis = initUtc)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { ms ->
                        pickedDate = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
                    }
                    showDatePicker = false
                }) { Text("Select") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Cancel") } },
        ) { DatePicker(state = state) }
    }

    if (showTimePicker) {
        val timeState = rememberTimePickerState(initialHour = pickedHour, initialMinute = pickedMinute)
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Select Time") },
            text = { TimePicker(state = timeState) },
            dismissButton = { TextButton(onClick = { showTimePicker = false }) { Text("Cancel") } },
            confirmButton = {
                TextButton(onClick = {
                    pickedHour = timeState.hour
                    pickedMinute = timeState.minute
                    showTimePicker = false
                }) { Text("Set Time") }
            },
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "New Reminder" else "Edit Reminder") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Reminder Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("reminder_dialog_title"),
                )
                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it },
                    label = { Text("Notes / Details (optional)") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { showDatePicker = true },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Filled.DateRange, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(pickedDate.format(DateTimeFormatter.ofPattern("dd MMM yy")), maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { showTimePicker = true },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Filled.AccessTime, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(String.format("%02d:%02d", pickedHour, pickedMinute), maxLines = 1)
                    }
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        confirmButton = {
            TextButton(
                onClick = {
                    val targetZdt = LocalDateTime.of(pickedDate, LocalTime.of(pickedHour, pickedMinute))
                        .atZone(ZoneId.systemDefault())
                    onSave(title, desc, targetZdt.toInstant().toEpochMilli())
                },
                enabled = title.isNotBlank(),
                modifier = Modifier.testTag("reminder_dialog_save"),
            ) { Text("Save") }
        },
    )
}
