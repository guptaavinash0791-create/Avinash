package com.example.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.components.MarkdownContent
import com.example.types.Message
import com.example.types.MessageRole
import com.example.types.StudyDifficulty
import com.example.types.StudySession
import com.example.types.StudySessionSummary
import com.example.types.StudyToolType

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StudyModeScreen(
    activeSession: StudySession?,
    lastSummary: StudySessionSummary?,
    difficulty: StudyDifficulty,
    messages: List<Message>,
    isStreaming: Boolean,
    onBack: () -> Unit,
    onSetDifficulty: (StudyDifficulty) -> Unit,
    onStartSession: (String, String, Int, Boolean) -> Unit,
    onToggleGoal: (String) -> Unit,
    onToggleFocusMode: () -> Unit,
    onUpdateNotes: (String) -> Unit,
    onEndSession: () -> Unit,
    onRunStudyTool: (StudyToolType, String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    var subject by remember(activeSession?.subject) {
        mutableStateOf(activeSession?.subject ?: "Computer Science")
    }
    var topic by remember(activeSession?.topic) {
        mutableStateOf(activeSession?.topic ?: "Recursion & Dynamic Programming")
    }
    var durationMinutes by remember { mutableIntStateOf(45) }
    var focusStart by remember { mutableStateOf(false) }

    val latestAssistant = remember(messages) {
        messages.lastOrNull { it.role == MessageRole.ASSISTANT }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Study Mode")
                        if (activeSession != null) {
                            Text(
                                text = if (activeSession.focusModeEnabled) "Focus UI Active • ${activeSession.targetMinutes}m" else "Active Session • ${activeSession.targetMinutes}m",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("study_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(id = R.string.cd_back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Session Control Card
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.38f)),
                    modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (activeSession == null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.MenuBook, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text("Start Study Session", style = MaterialTheme.typography.titleMedium)
                            }
                            OutlinedTextField(
                                value = subject,
                                onValueChange = { subject = it },
                                label = { Text("Subject") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("study_subject_input")
                            )
                            OutlinedTextField(
                                value = topic,
                                onValueChange = { topic = it },
                                label = { Text("Topic / Doubt") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("study_topic_input")
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Duration: $durationMinutes mins", style = MaterialTheme.typography.labelLarge)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf(25, 45, 60).forEach { mins ->
                                        FilterChip(
                                            selected = durationMinutes == mins,
                                            onClick = { durationMinutes = mins },
                                            label = { Text("${mins}m") }
                                        )
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Focus UI Mode", style = MaterialTheme.typography.bodyMedium)
                                Switch(checked = focusStart, onCheckedChange = { focusStart = it })
                            }
                            Button(
                                onClick = { onStartSession(subject, topic, durationMinutes, focusStart) },
                                modifier = Modifier.fillMaxWidth().testTag("start_study_session_button")
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                                Text("Start Session")
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${activeSession.subject}: ${activeSession.topic}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "Target: ${activeSession.targetMinutes} mins • ${activeSession.completedGoals.size}/${activeSession.goals.size} goals done",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                OutlinedButton(
                                    onClick = onEndSession,
                                    modifier = Modifier.testTag("end_study_session_button")
                                ) {
                                    Icon(Icons.Rounded.Stop, contentDescription = null)
                                    Text("End")
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Focus UI", style = MaterialTheme.typography.bodySmall)
                                Switch(
                                    checked = activeSession.focusModeEnabled,
                                    onCheckedChange = { onToggleFocusMode() }
                                )
                            }
                            activeSession.goals.forEach { goal ->
                                val done = activeSession.completedGoals.contains(goal)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onToggleGoal(goal) }
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = if (done) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                        contentDescription = null,
                                        tint = if (done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(goal, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            OutlinedTextField(
                                value = activeSession.notes,
                                onValueChange = onUpdateNotes,
                                label = { Text("Quick Study Notes") },
                                minLines = 2,
                                maxLines = 4,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            // End-of-session summary
            if (lastSummary != null) {
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("Study Session Summary (${lastSummary.durationMinutes} min)", style = MaterialTheme.typography.titleSmall)
                            Text("Learned: ${lastSummary.learnedSummary}", style = MaterialTheme.typography.bodySmall)
                            if (lastSummary.pendingTopics.isNotEmpty()) {
                                Text("Pending: ${lastSummary.pendingTopics.joinToString(", ")}", style = MaterialTheme.typography.bodySmall)
                            }
                            Text("Revision Tip: ${lastSummary.suggestedRevision}", style = MaterialTheme.typography.bodySmall)
                            Text("Next Session: ${lastSummary.nextSessionSuggestion}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }

            // Difficulty & Study Tools
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Explanation Depth", style = MaterialTheme.typography.titleSmall)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StudyDifficulty.entries.forEach { level ->
                                FilterChip(
                                    selected = difficulty == level,
                                    onClick = { onSetDifficulty(level) },
                                    label = { Text(level.label) },
                                    modifier = Modifier.testTag("difficulty_${level.name.lowercase()}")
                                )
                            }
                        }

                        Text("Study Tools", style = MaterialTheme.typography.titleSmall)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            StudyToolType.entries.forEach { tool ->
                                FilterChip(
                                    selected = false,
                                    onClick = { onRunStudyTool(tool, subject, topic) },
                                    label = { Text(tool.label) },
                                    modifier = Modifier.testTag("study_tool_${tool.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            }

            // Latest AI Study Answer
            if (latestAssistant != null) {
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Mikasa Study Output", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                                if (isStreaming) {
                                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                                }
                            }
                            if (latestAssistant.content.isNotBlank()) {
                                MarkdownContent(text = latestAssistant.content)
                            }
                        }
                    }
                }
            }
        }
    }
}
