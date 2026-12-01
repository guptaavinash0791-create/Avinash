package com.example.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.types.AppSettings
import com.example.types.ElevenLabsConnectionStatus
import com.example.types.ElevenLabsDiagnostics
import com.example.types.TestVoiceStatus
import com.example.types.VoiceProviderType
import com.example.types.VoiceRuntimeState
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.StatusRose
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun VoiceProviderSelector(
    selectedProvider: VoiceProviderType,
    onSelectProvider: (VoiceProviderType) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("Voice Provider", style = MaterialTheme.typography.titleSmall)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            VoiceProviderType.entries.forEach { provider ->
                val selected = selectedProvider == provider
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (selected) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f)
                    },
                    border = BorderStroke(
                        1.dp,
                        if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onSelectProvider(provider) }
                        .testTag("voice_provider_${provider.name.lowercase()}")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = provider.displayName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = provider.subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ElevenLabsVoiceCard(
    settings: AppSettings,
    diagnostics: ElevenLabsDiagnostics,
    onSaveApiKey: (String) -> Unit,
    onClearApiKey: () -> Unit,
    onTestConnection: () -> Unit,
    onRefreshVoices: () -> Unit,
    onSaveVoiceId: (String, String) -> Unit,
    onPreviewVoice: (String, String) -> Unit,
    onStabilityChange: (Float) -> Unit,
    onSimilarityChange: (Float) -> Unit,
    onStyleChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var keyDraft by remember { mutableStateOf("") }
    var showKey by remember { mutableStateOf(false) }
    var voiceIdDraft by remember(settings.elevenLabsVoiceId) {
        mutableStateOf(settings.elevenLabsVoiceId)
    }

    val isTesting = diagnostics.status == ElevenLabsConnectionStatus.TESTING
    val isConnected = diagnostics.status == ElevenLabsConnectionStatus.CONNECTED

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("elevenlabs_voice_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header + Status Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "ElevenLabs Voice",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                val badgeColors = when (diagnostics.status) {
                    ElevenLabsConnectionStatus.CONNECTED ->
                        StatusEmerald.copy(alpha = 0.16f) to StatusEmerald
                    ElevenLabsConnectionStatus.TESTING ->
                        MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
                    ElevenLabsConnectionStatus.NOT_CONFIGURED ->
                        MaterialTheme.colorScheme.surfaceContainerHighest to MaterialTheme.colorScheme.onSurfaceVariant
                    else -> StatusRose.copy(alpha = 0.16f) to StatusRose
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = badgeColors.first
                ) {
                    Text(
                        text = diagnostics.status.displayLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = badgeColors.second,
                        modifier = Modifier
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                            .testTag("elevenlabs_connection_badge")
                    )
                }
            }

            // Masked API Key Display
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Key,
                    contentDescription = null,
                    tint = if (settings.hasElevenLabsApiKey && isConnected) StatusEmerald else StatusAmber,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = if (settings.hasElevenLabsApiKey) {
                        "Saved ${settings.maskedElevenLabsKeyPreview}"
                    } else {
                        "Not configured (stored encrypted on-device)"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (settings.hasElevenLabsApiKey) {
                        if (isConnected) StatusEmerald else MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.testTag("elevenlabs_masked_key_status")
                )
            }

            OutlinedTextField(
                value = keyDraft,
                onValueChange = { keyDraft = it },
                label = { Text(if (settings.hasElevenLabsApiKey) "Update ElevenLabs API Key" else "ElevenLabs API Key") },
                placeholder = { Text("Enter API Key") },
                singleLine = true,
                visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(
                        onClick = { showKey = !showKey },
                        modifier = Modifier.testTag("toggle_elevenlabs_key_visibility")
                    ) {
                        Icon(
                            imageVector = if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = if (showKey) "Hide ElevenLabs API key" else "Show ElevenLabs API key"
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("elevenlabs_api_key_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        onSaveApiKey(keyDraft)
                        keyDraft = ""
                        showKey = false
                    },
                    enabled = keyDraft.isNotBlank() && !isTesting,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("save_elevenlabs_key_button")
                ) {
                    Text(if (settings.hasElevenLabsApiKey) "Update API Key" else "Save API Key")
                }

                if (settings.hasElevenLabsApiKey) {
                    OutlinedButton(
                        onClick = onClearApiKey,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("remove_elevenlabs_key_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Remove API Key",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Remove API Key", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            OutlinedButton(
                onClick = onTestConnection,
                enabled = settings.hasElevenLabsApiKey && !isTesting,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("test_elevenlabs_connection_button")
            ) {
                if (isTesting) {
                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Testing ElevenLabs…")
                } else {
                    Icon(Icons.Rounded.NetworkCheck, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Test Connection")
                }
            }

            if (diagnostics.statusMessage.isNotBlank()) {
                val msgColor = when {
                    isConnected -> StatusEmerald
                    isTesting -> MaterialTheme.colorScheme.onSurface
                    diagnostics.status == ElevenLabsConnectionStatus.NOT_CONFIGURED -> MaterialTheme.colorScheme.onSurfaceVariant
                    else -> StatusRose
                }
                Text(
                    text = diagnostics.statusMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = msgColor,
                    modifier = Modifier.testTag("elevenlabs_status_message")
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            // Voice ID Field + Save Voice + Test Voice
            Text("Voice ID", style = MaterialTheme.typography.titleSmall)
            OutlinedTextField(
                value = voiceIdDraft,
                onValueChange = { voiceIdDraft = it },
                label = { Text("Enter ElevenLabs Voice ID") },
                placeholder = { Text("e.g. voice_id from your account") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("elevenlabs_voice_id_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { onSaveVoiceId(voiceIdDraft, "") },
                    enabled = voiceIdDraft.isNotBlank(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("save_elevenlabs_voice_button")
                ) {
                    Text("Save Voice")
                }
                OutlinedButton(
                    onClick = { onPreviewVoice(voiceIdDraft, "") },
                    enabled = voiceIdDraft.isNotBlank() && settings.hasElevenLabsApiKey,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("test_elevenlabs_voice_button")
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Test Voice")
                }
            }

            // Available Voices List
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Available Voices", style = MaterialTheme.typography.titleSmall)
                OutlinedButton(
                    onClick = onRefreshVoices,
                    enabled = settings.hasElevenLabsApiKey && !isTesting,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("refresh_elevenlabs_voices_button")
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh voices", modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Load Voices", style = MaterialTheme.typography.labelSmall)
                }
            }

            if (diagnostics.availableVoices.isEmpty()) {
                Text(
                    text = if (settings.hasElevenLabsApiKey) {
                        "Tap Test Connection or Load Voices to list voices from your ElevenLabs account."
                    } else {
                        "Add your ElevenLabs API key to fetch available voices."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.testTag("elevenlabs_available_voices_list")
                ) {
                    diagnostics.availableVoices.forEach { voice ->
                        val isActive = settings.elevenLabsVoiceId == voice.voiceId
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isActive) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            } else {
                                MaterialTheme.colorScheme.surface.copy(alpha = 0.65f)
                            },
                            border = BorderStroke(
                                1.dp,
                                if (isActive) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("elevenlabs_voice_row_${voice.voiceId}")
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = voice.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = buildString {
                                                append("ID: ${voice.voiceId}")
                                                if (voice.accent.isNotBlank()) append(" • ${voice.accent}")
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (isActive) {
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = StatusEmerald.copy(alpha = 0.16f)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.CheckCircle,
                                                    contentDescription = null,
                                                    tint = StatusEmerald,
                                                    modifier = Modifier.size(12.dp)
                                                )
                                                Text(
                                                    text = "Active Voice",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = StatusEmerald,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { onPreviewVoice(voice.voiceId, voice.name) },
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        modifier = Modifier.testTag("preview_el_voice_${voice.voiceId}")
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Preview", style = MaterialTheme.typography.labelSmall)
                                    }
                                    Button(
                                        onClick = {
                                            voiceIdDraft = voice.voiceId
                                            onSaveVoiceId(voice.voiceId, voice.name)
                                        },
                                        enabled = !isActive,
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                        modifier = Modifier.testTag("select_el_voice_${voice.voiceId}")
                                    ) {
                                        Text(
                                            if (isActive) "Selected" else "Select",
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            // Voice Tuning Sliders
            ElevenLabsSliderRow(
                label = "Voice Stability",
                value = settings.elevenLabsStability,
                onValueChange = onStabilityChange
            )
            ElevenLabsSliderRow(
                label = "Voice Similarity",
                value = settings.elevenLabsSimilarity,
                onValueChange = onSimilarityChange
            )
            ElevenLabsSliderRow(
                label = "Style / Expressiveness",
                value = settings.elevenLabsStyle,
                onValueChange = onStyleChange
            )
        }
    }
}

@Composable
private fun ElevenLabsSliderRow(
    label: String,
    value: Float,
    onValueChange: (Float) -> Unit
) {
    val formatted = String.format(Locale.US, "%.2f", value)
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.bodySmall)
            Text(
                formatted,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = value,
            onValueChange = { onValueChange((it * 20).roundToInt() / 20f) },
            valueRange = 0.0f..1.0f
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TestMikasaVoicePanel(
    voiceRuntimeState: VoiceRuntimeState,
    onGenerateAndPlay: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var testSentence by remember {
        mutableStateOf("Hi Avinash, main Mikasa hoon. Kaise ho?")
    }
    val pronunciationSamples = remember {
        listOf(
            "Kaise hai?",
            "Sab theek hai.",
            "Ye kya hai?",
            "Main tumhari help karti hoon.",
            "Aap kaise hain?",
            "Woh log ready hain."
        )
    }

    val statusColor = when (voiceRuntimeState.testVoiceStatus) {
        TestVoiceStatus.PLAYING, TestVoiceStatus.COMPLETED -> StatusEmerald
        TestVoiceStatus.GENERATING -> MaterialTheme.colorScheme.primary
        TestVoiceStatus.ERROR -> StatusRose
        TestVoiceStatus.IDLE -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("test_mikasa_voice_panel")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Test Mikasa Voice", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Surface(
                    shape = RoundedCornerShape(50),
                    color = statusColor.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = voiceRuntimeState.testVoiceStatus.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                            .testTag("test_voice_status_badge")
                    )
                }
            }

            OutlinedTextField(
                value = testSentence,
                onValueChange = { testSentence = it },
                label = { Text("Type test sentence") },
                placeholder = { Text("Hi Avinash, main Mikasa hoon. Kaise ho?") },
                maxLines = 3,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("test_mikasa_sentence_input")
            )

            Text(
                text = "Hindi / Hinglish Pronunciation Samples",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                pronunciationSamples.forEach { sample ->
                    Surface(
                        onClick = {
                            testSentence = sample
                            onGenerateAndPlay(sample)
                        },
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = sample,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { onGenerateAndPlay(testSentence) },
                    enabled = testSentence.isNotBlank() && voiceRuntimeState.testVoiceStatus != TestVoiceStatus.GENERATING,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("generate_and_play_test_voice_button")
                ) {
                    if (voiceRuntimeState.testVoiceStatus == TestVoiceStatus.GENERATING) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Generating…")
                    } else {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Generate & Play")
                    }
                }

                OutlinedButton(
                    onClick = {
                        val phrase = "Kaise hai? Sab theek hai. Main tumhari help karti hoon. Aap kaise hain?"
                        testSentence = phrase
                        onGenerateAndPlay(phrase)
                    },
                    enabled = voiceRuntimeState.testVoiceStatus != TestVoiceStatus.GENERATING,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("test_pronunciation_button")
                ) {
                    Text("Test Pronunciation", style = MaterialTheme.typography.labelSmall)
                }
            }

            if (voiceRuntimeState.testVoiceMessage.isNotBlank()) {
                Text(
                    text = voiceRuntimeState.testVoiceMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = statusColor,
                    modifier = Modifier.testTag("test_voice_feedback_message")
                )
            }

            if (!voiceRuntimeState.fallbackNotice.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = StatusAmber.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, StatusAmber.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("voice_fallback_notice_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = StatusAmber,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = voiceRuntimeState.fallbackNotice,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}
