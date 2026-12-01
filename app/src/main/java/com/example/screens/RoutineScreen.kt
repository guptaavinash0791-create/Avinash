package com.example.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EventRepeat
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.types.ReminderItem
import com.example.types.RoutineActionType
import com.example.types.RoutineItem
import com.example.types.RoutineTriggerType

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RoutineScreen(
    routines: List<RoutineItem>,
    reminders: List<ReminderItem>,
    onBack: () -> Unit,
    onCreateRoutine: (String, RoutineTriggerType, String, String, RoutineActionType, String) -> Unit,
    onToggleRoutine: (String) -> Unit,
    onDeleteRoutine: (String) -> Unit,
    onRunRoutine: (RoutineItem) -> Unit,
    onCreateReminder: (String, String, String, String) -> Unit,
    onToggleReminder: (String) -> Unit,
    onDeleteReminder: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var showCreateRoutine by remember { mutableStateOf(false) }
    var showCreateReminder by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Routines & Reminders") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("routines_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(id = R.string.cd_back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                )
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    if (selectedTab == 0) showCreateRoutine = true else showCreateReminder = true
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .navigationBarsPadding()
                    .testTag("add_routine_or_reminder_fab")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = if (selectedTab == 0) "Create routine" else "Create reminder")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
        ) {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Routines (${routines.size})") },
                    icon = { Icon(Icons.Rounded.EventRepeat, contentDescription = null) },
                    modifier = Modifier.testTag("tab_routines")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Reminders (${reminders.size})") },
                    icon = { Icon(Icons.Rounded.Alarm, contentDescription = null) },
                    modifier = Modifier.testTag("tab_reminders")
                )
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (selectedTab == 0) {
                    if (routines.isEmpty()) {
                        item {
                            EmptyPlanCard(
                                title = "Koi routine abhi setup nahi hai",
                                subtitle = "Tap + to build a daily study, coding, or reminder routine."
                            )
                        }
                    } else {
                        items(routines, key = { it.id }) { routine ->
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = routine.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                text = "${routine.triggerType.label} • ${routine.timeLabel} • ${routine.repeatDays}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        Switch(
                                            checked = routine.isEnabled,
                                            onCheckedChange = { onToggleRoutine(routine.id) }
                                        )
                                    }
                                    Text(
                                        text = "Action: ${routine.actionType.label}" +
                                            if (routine.actionPayload.isNotBlank()) " — ${routine.actionPayload}" else "",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End
                                    ) {
                                        TextButton(onClick = { onRunRoutine(routine) }) {
                                            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                                            Text("Run Now")
                                        }
                                        IconButton(onClick = { onDeleteRoutine(routine.id) }) {
                                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete routine")
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    if (reminders.isEmpty()) {
                        item {
                            EmptyPlanCard(
                                title = "Koi reminder saved nahi hai",
                                subtitle = "Tap + or tell Mikasa in chat: \"Kal 7 baje maths padhne yaad dilana\"."
                            )
                        }
                    } else {
                        items(reminders, key = { it.id }) { rem ->
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    IconButton(onClick = { onToggleReminder(rem.id) }) {
                                        Icon(
                                            imageVector = if (rem.isCompleted) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                            contentDescription = "Toggle reminder",
                                            tint = if (rem.isCompleted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = rem.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            textDecoration = if (rem.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                                        )
                                        Text(
                                            text = "${rem.scheduledTimeLabel} • ${rem.repeatLabel}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    IconButton(onClick = { onDeleteReminder(rem.id) }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete reminder")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateRoutine) {
        var name by remember { mutableStateOf("") }
        var trigger by remember { mutableStateOf(RoutineTriggerType.DAILY) }
        var timeLabel by remember { mutableStateOf("07:00 PM") }
        var repeatDays by remember { mutableStateOf("Daily") }
        var action by remember { mutableStateOf(RoutineActionType.START_STUDY_MODE) }
        var payload by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showCreateRoutine = false },
            title = { Text("Create Routine") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Routine Name") },
                        placeholder = { Text("e.g., Evening Study Routine") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = timeLabel,
                            onValueChange = { timeLabel = it },
                            label = { Text("Time") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = repeatDays,
                            onValueChange = { repeatDays = it },
                            label = { Text("Repeat") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Text("Trigger", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        RoutineTriggerType.entries.forEach { t ->
                            FilterChip(
                                selected = trigger == t,
                                onClick = { trigger = t },
                                label = { Text(t.label, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    Text("Action", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        RoutineActionType.entries.forEach { a ->
                            FilterChip(
                                selected = action == a,
                                onClick = { action = a },
                                label = { Text(a.label, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = payload,
                        onValueChange = { payload = it },
                        label = { Text("Topic / Note / Message (Optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCreateRoutine(name, trigger, timeLabel, repeatDays, action, payload)
                        showCreateRoutine = false
                    },
                    enabled = name.isNotBlank()
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateRoutine = false }) { Text("Cancel") }
            }
        )
    }

    if (showCreateReminder) {
        var title by remember { mutableStateOf("") }
        var timeLabel by remember { mutableStateOf("Tomorrow • 07:00 AM") }
        var repeat by remember { mutableStateOf("Once") }
        var notes by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showCreateReminder = false },
            title = { Text("Create Reminder") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Reminder Title") },
                        placeholder = { Text("e.g., Revise Kotlin Coroutines") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = timeLabel,
                        onValueChange = { timeLabel = it },
                        label = { Text("When") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = repeat,
                        onValueChange = { repeat = it },
                        label = { Text("Repeat (Once / Daily / Weekdays)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Notes (Optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCreateReminder(title, notes, timeLabel, repeat)
                        showCreateReminder = false
                    },
                    enabled = title.isNotBlank()
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateReminder = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun EmptyPlanCard(title: String, subtitle: String) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.7f),
        modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp)
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
