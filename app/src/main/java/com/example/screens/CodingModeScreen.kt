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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.components.MarkdownContent
import com.example.types.CodingActionType
import com.example.types.CodingLanguage
import com.example.types.Message
import com.example.types.MessageRole

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CodingModeScreen(
    selectedLanguage: CodingLanguage,
    selectedAction: CodingActionType,
    messages: List<Message>,
    isStreaming: Boolean,
    onBack: () -> Unit,
    onSelectLanguage: (CodingLanguage) -> Unit,
    onSelectAction: (CodingActionType) -> Unit,
    onRunCodingPrompt: (String, CodingLanguage?) -> Unit,
    modifier: Modifier = Modifier
) {
    var codeInput by remember { mutableStateOf("") }
    var convertTarget by remember { mutableStateOf(CodingLanguage.PYTHON) }

    val latestAssistant = remember(messages) {
        messages.lastOrNull { it.role == MessageRole.ASSISTANT }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Coding Mode") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("coding_back_button")) {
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
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Code, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("Language", style = MaterialTheme.typography.titleSmall)
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CodingLanguage.entries.forEach { lang ->
                                FilterChip(
                                    selected = selectedLanguage == lang,
                                    onClick = { onSelectLanguage(lang) },
                                    label = { Text(lang.label) },
                                    modifier = Modifier.testTag("coding_lang_${lang.name.lowercase()}")
                                )
                            }
                        }

                        Text("Action", style = MaterialTheme.typography.titleSmall)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CodingActionType.entries.forEach { action ->
                                FilterChip(
                                    selected = selectedAction == action,
                                    onClick = { onSelectAction(action) },
                                    label = { Text(action.label) },
                                    modifier = Modifier.testTag("coding_action_${action.name.lowercase()}")
                                )
                            }
                        }

                        if (selectedAction == CodingActionType.CONVERT_LANGUAGE) {
                            Text("Convert To", style = MaterialTheme.typography.labelLarge)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                CodingLanguage.entries.filter { it != selectedLanguage && it != CodingLanguage.OTHER }.forEach { target ->
                                    FilterChip(
                                        selected = convertTarget == target,
                                        onClick = { convertTarget = target },
                                        label = { Text(target.label, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = codeInput,
                            onValueChange = { codeInput = it },
                            label = { Text("Paste code, error log, or coding prompt") },
                            placeholder = { Text("e.g., fun fib(n: Int): Int { ... }") },
                            minLines = 4,
                            maxLines = 10,
                            modifier = Modifier.fillMaxWidth().testTag("coding_prompt_input")
                        )

                        Button(
                            onClick = {
                                onRunCodingPrompt(
                                    codeInput,
                                    if (selectedAction == CodingActionType.CONVERT_LANGUAGE) convertTarget else null
                                )
                            },
                            enabled = codeInput.isNotBlank() && !isStreaming,
                            modifier = Modifier.fillMaxWidth().testTag("run_coding_button")
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                            Text(if (isStreaming) "Analyzing…" else "Run ${selectedAction.label}")
                        }
                    }
                }
            }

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
                                Text("Mikasa Coding Output", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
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
