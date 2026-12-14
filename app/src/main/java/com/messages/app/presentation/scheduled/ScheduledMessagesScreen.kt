package com.messages.app.presentation.scheduled

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.messages.app.core.ui.DateTimeFormatter
import com.messages.app.core.ui.EmptyStateView
import com.messages.app.core.ui.MessagesIcons
import com.messages.app.domain.model.ScheduledSms
import com.messages.app.domain.model.ScheduledSmsStatus
import com.messages.app.domain.model.SimInfo
import java.util.Calendar

/**
 * Screen 12: Scheduled Messages
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduledMessagesScreen(
    scheduledMessages: List<ScheduledSms>,
    activeSims: List<SimInfo>,
    canScheduleExactAlarms: Boolean,
    hasSmsPermission: Boolean,
    onSaveScheduled: (ScheduledSms) -> Unit,
    onCancelScheduled: (Long) -> Unit,
    onDeleteScheduled: (Long) -> Unit,
    onSendNow: (ScheduledSms) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var editingItem by remember { mutableStateOf<ScheduledSms?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Scheduled SMS") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showCreateDialog = true },
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text("Schedule SMS") },
                modifier = Modifier.testTag("schedule_sms_fab")
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (scheduledMessages.isEmpty()) {
                EmptyStateView(
                    title = "No scheduled messages",
                    subtitle = "Queue reminders or birthday wishes to send automatically at a chosen date and time.",
                    showIllustration = false,
                    actionLabel = "Schedule a message",
                    onAction = { showCreateDialog = true },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(scheduledMessages, key = { it.id }) { item ->
                        ScheduledSmsCard(
                            item = item,
                            formattedWhen = DateTimeFormatter.formatFullDateTime(context, item.scheduledAtMillis),
                            onEdit = { editingItem = item },
                            onSendNow = { onSendNow(item) },
                            onCancel = { onCancelScheduled(item.id) },
                            onDelete = { onDeleteScheduled(item.id) }
                        )
                    }
                    item(key = "bottom_pad") {
                        Spacer(modifier = Modifier.height(76.dp))
                    }
                }
            }
        }
    }

    if (showCreateDialog || editingItem != null) {
        ComposeScheduledSmsDialog(
            initial = editingItem,
            activeSims = activeSims,
            hasSmsPermission = hasSmsPermission,
            onDismiss = {
                showCreateDialog = false
                editingItem = null
            },
            onSave = { item ->
                showCreateDialog = false
                editingItem = null
                onSaveScheduled(item)
            }
        )
    }
}

@Composable
private fun ScheduledSmsCard(
    item: ScheduledSms,
    formattedWhen: String,
    onEdit: () -> Unit,
    onSendNow: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = item.recipientName?.takeIf { it.isNotBlank() } ?: item.recipientAddress,
                    style = MaterialTheme.typography.titleMedium
                )
                AssistChip(
                    onClick = {},
                    label = { Text(item.status.name) }
                )
            }
            Text(
                text = formattedWhen,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(item.body, style = MaterialTheme.typography.bodyMedium)
            if (!item.errorMessage.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = item.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                if (item.status == ScheduledSmsStatus.PENDING) {
                    IconButton(onClick = onSendNow) {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send now")
                    }
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Edit")
                    }
                    IconButton(onClick = onCancel) {
                        Icon(MessagesIcons.Cancel, contentDescription = "Cancel")
                    }
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.Delete, contentDescription = "Delete")
                }
            }
        }
    }
}

@Composable
fun ComposeScheduledSmsDialog(
    initial: ScheduledSms?,
    activeSims: List<SimInfo>,
    hasSmsPermission: Boolean,
    onDismiss: () -> Unit,
    onSave: (ScheduledSms) -> Unit
) {
    val context = LocalContext.current
    var recipient by remember { mutableStateOf(initial?.recipientAddress.orEmpty()) }
    var body by remember { mutableStateOf(initial?.body.orEmpty()) }
    var scheduledMillis by remember {
        mutableLongStateOf(initial?.scheduledAtMillis ?: (System.currentTimeMillis() + 30 * 60_000L))
    }
    var selectedSubId by remember {
        mutableIntStateOf(initial?.subscriptionId ?: activeSims.firstOrNull()?.subscriptionId ?: -1)
    }
    var showDateTimePicker by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Schedule SMS" else "Edit scheduled SMS") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = recipient,
                    onValueChange = { recipient = it },
                    label = { Text("Recipient phone number") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = body,
                    onValueChange = { body = it },
                    label = { Text("Message") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = { showDateTimePicker = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(MessagesIcons.Schedule, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(DateTimeFormatter.formatFullDateTime(context, scheduledMillis))
                }
                if (activeSims.size > 1) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        activeSims.forEach { sim ->
                            AssistChip(
                                onClick = { selectedSubId = sim.subscriptionId },
                                label = {
                                    Text(
                                        if (selectedSubId == sim.subscriptionId) "✓ ${sim.slotLabel}" else sim.slotLabel
                                    )
                                }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = recipient.isNotBlank() && body.isNotBlank(),
                onClick = {
                    onSave(
                        (initial ?: ScheduledSms(
                            recipientAddress = recipient.trim(),
                            recipientName = null,
                            body = body.trim(),
                            scheduledAtMillis = scheduledMillis,
                            subscriptionId = selectedSubId
                        )).copy(
                            recipientAddress = recipient.trim(),
                            body = body.trim(),
                            scheduledAtMillis = scheduledMillis,
                            subscriptionId = selectedSubId,
                            status = ScheduledSmsStatus.PENDING
                        )
                    )
                }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )

    if (showDateTimePicker) {
        ScheduleDateTimeDialog(
            initialMillis = scheduledMillis,
            onDismiss = { showDateTimePicker = false },
            onConfirm = { picked ->
                scheduledMillis = picked
                showDateTimePicker = false
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduleDateTimeDialog(
    initialMillis: Long,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit
) {
    val initCal = remember(initialMillis) {
        Calendar.getInstance().apply { timeInMillis = initialMillis }
    }
    var step by remember { mutableIntStateOf(0) } // 0 = Date, 1 = Time
    val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
    val timePickerState = rememberTimePickerState(
        initialHour = initCal.get(Calendar.HOUR_OF_DAY),
        initialMinute = initCal.get(Calendar.MINUTE)
    )

    if (step == 0) {
        DatePickerDialog(
            onDismissRequest = onDismiss,
            confirmButton = {
                TextButton(onClick = { step = 1 }) { Text("Next") }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    } else {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Select send time") },
            text = { TimePicker(state = timePickerState) },
            confirmButton = {
                TextButton(onClick = {
                    val selectedDateMillis = datePickerState.selectedDateMillis ?: initialMillis
                    val utcCal = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
                        timeInMillis = selectedDateMillis
                    }
                    val localCal = Calendar.getInstance().apply {
                        set(Calendar.YEAR, utcCal.get(Calendar.YEAR))
                        set(Calendar.MONTH, utcCal.get(Calendar.MONTH))
                        set(Calendar.DAY_OF_MONTH, utcCal.get(Calendar.DAY_OF_MONTH))
                        set(Calendar.HOUR_OF_DAY, timePickerState.hour)
                        set(Calendar.MINUTE, timePickerState.minute)
                        set(Calendar.SECOND, 0)
                        set(Calendar.MILLISECOND, 0)
                    }
                    onConfirm(localCal.timeInMillis)
                }) {
                    Text("Confirm")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        )
    }
}
