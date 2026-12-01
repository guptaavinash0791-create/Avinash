package com.example.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.HeadsetMic
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.types.AppSettings
import com.example.types.MicPermissionState
import com.example.types.MikasaVoiceProfile
import com.example.types.SpeechSpeedPreset
import com.example.types.TestVoiceStatus
import com.example.types.VoiceLanguage
import com.example.types.VoiceRuntimeState
import com.example.types.WakeWordSensitivityLevel
import com.example.types.WakeWordStatus
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.StatusRose
import com.example.utils.LanguageDetector
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VoiceSettingsSection(
    settings: AppSettings,
    voiceRuntimeState: VoiceRuntimeState,
    onVoiceEnabledChange: (Boolean) -> Unit,
    onSelectTtsEngine: (String) -> Unit = {},
    onSelectVoiceProfile: (MikasaVoiceProfile) -> Unit = {},
    onPreviewVoiceProfile: (MikasaVoiceProfile) -> Unit = {},
    onGeminiLiveEnabledChange: (Boolean) -> Unit = {},
    onRunTestMikasaVoice: (String) -> Unit = {},
    onStopSpeaking: () -> Unit = {},
    onRequestMicPermission: () -> Unit,
    onVoiceLanguageChange: (VoiceLanguage) -> Unit,
    onPreferredLanguageTagChange: (String) -> Unit = {},
    onSpeechNormalizerChange: (Boolean) -> Unit = {},
    onSelectVoiceId: (String) -> Unit,
    onPreviewVoice: (String) -> Unit,
    onSpeechSpeedPresetChange: (SpeechSpeedPreset) -> Unit,
    onSpeechSpeedChange: (Float) -> Unit,
    onPitchChange: (Float) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onAutoSpeakChange: (Boolean) -> Unit,
    onHandsFreeChange: (Boolean) -> Unit,
    onInterruptMikasaChange: (Boolean) -> Unit = {},
    onTestVoice: () -> Unit,
    onWakeWordEnabledChange: (Boolean) -> Unit = {},
    onWakeWordSensitivityChange: (Float) -> Unit = {},
    onWakePhraseChange: (String) -> Unit,
    onWakeWordSetupClick: () -> Unit,
    onTestWakeWord: () -> Unit = {},
    onOpenBatterySettings: () -> Unit = {},
    onSelectVoicePersonalityId: (String) -> Unit = {},
    onEmotionAwareVoiceChange: (Boolean) -> Unit = {},
    onAutoVoiceSelectionChange: (Boolean) -> Unit = {},
    onResetVoiceSettings: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var engineMenuExpanded by remember { mutableStateOf(false) }
    var voiceMenuExpanded by remember { mutableStateOf(false) }
    var wakePhraseDraft by remember(settings.wakePhrase) { mutableStateOf(settings.wakePhrase) }
    var showWakePhraseEditor by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Voice Enabled Toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text("Voice Enabled", style = MaterialTheme.typography.bodyLarge)
                Text(
                    "Speech recognition & spoken replies",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = settings.voiceEnabled,
                onCheckedChange = onVoiceEnabledChange,
                modifier = Modifier.testTag("voice_enabled_switch")
            )
        }

        // Microphone Permission & Live Voice Status Card
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Mic,
                        contentDescription = null,
                        tint = when (voiceRuntimeState.micPermission) {
                            MicPermissionState.GRANTED -> StatusEmerald
                            MicPermissionState.DENIED -> MaterialTheme.colorScheme.error
                            else -> StatusAmber
                        },
                        modifier = Modifier.size(18.dp)
                    )
                    Column {
                        Text("Microphone Status", style = MaterialTheme.typography.labelMedium)
                        Text(
                            text = "${voiceRuntimeState.micPermission.label} • ${voiceRuntimeState.sessionState.statusMessage}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (voiceRuntimeState.micPermission != MicPermissionState.GRANTED &&
                    voiceRuntimeState.micPermission != MicPermissionState.UNAVAILABLE
                ) {
                    OutlinedButton(
                        onClick = onRequestMicPermission,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("settings_request_mic_button")
                    ) {
                        Text("Allow", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        // Active Natural Female Voice Readout
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.32f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = "Active Mikasa Voice • ${settings.selectedVoiceProfile.title}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "On-Device: ${voiceRuntimeState.activeTtsVoiceName} (${voiceRuntimeState.activeEngineLabel}) • Gemini Live: ${settings.selectedVoiceProfile.liveVoiceName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // TTS Engine Selection (Auto-detected on device with automatic fallback)
        Text("TTS Engine", style = MaterialTheme.typography.titleSmall)
        val availableEngines = voiceRuntimeState.availableEngines
        val selectedEngineDisplay = remember(availableEngines, settings.selectedTtsEngine, voiceRuntimeState.activeEngineLabel) {
            availableEngines.firstOrNull { it.packageName == settings.selectedTtsEngine }?.label
                ?: voiceRuntimeState.activeEngineLabel
        }
        Box(modifier = Modifier.fillMaxWidth()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = availableEngines.isNotEmpty()) {
                        engineMenuExpanded = true
                    }
                    .testTag("tts_engine_dropdown")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = selectedEngineDisplay,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1
                        )
                        Text(
                            text = "${availableEngines.size.coerceAtLeast(1)} engine(s) available • auto-fallback enabled",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.ArrowDropDown,
                        contentDescription = "Select TTS engine"
                    )
                }
            }

            DropdownMenu(
                expanded = engineMenuExpanded,
                onDismissRequest = { engineMenuExpanded = false }
            ) {
                if (availableEngines.isEmpty()) {
                    DropdownMenuItem(
                        text = { Text("System Default Engine") },
                        onClick = {
                            onSelectTtsEngine("")
                            engineMenuExpanded = false
                        }
                    )
                } else {
                    availableEngines.forEach { engine ->
                        DropdownMenuItem(
                            text = { Text(engine.label) },
                            onClick = {
                                onSelectTtsEngine(engine.packageName)
                                engineMenuExpanded = false
                            }
                        )
                    }
                }
            }
        }

        // Voice Studio (20 Distinct Voice Personalities)
        Text("Voice Studio (20 Voice Personalities)", style = MaterialTheme.typography.titleMedium)
        Text(
            text = "Choose from 20 professional emotional and assistant voice personalities with automatic context modulation",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text("Emotion-Aware Voice", style = MaterialTheme.typography.bodyLarge)
                Text(
                    "Modulate pitch & prosody based on response tone (Happy, Sad, Excited, Calm, etc.)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = settings.emotionAwareVoiceEnabled,
                onCheckedChange = onEmotionAwareVoiceChange,
                modifier = Modifier.testTag("emotion_aware_voice_switch")
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text("Auto Voice Selection", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Automatically select best voice personality for coding, stories, or jokes",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = settings.autoVoiceSelectionEnabled,
                onCheckedChange = onAutoVoiceSelectionChange,
                modifier = Modifier.testTag("auto_voice_selection_switch")
            )
        }

        var voiceStudioExpanded by remember { mutableStateOf(false) }
        val currentPersonality = remember(settings.selectedVoicePersonalityId) {
            com.example.types.VoicePersonalityRegistry.getById(settings.selectedVoicePersonalityId)
        }

        Box(modifier = Modifier.fillMaxWidth()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { voiceStudioExpanded = true }
                    .testTag("voice_personality_dropdown")
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = currentPersonality.name,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "${currentPersonality.description} • Emotion: ${currentPersonality.emotion}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(imageVector = Icons.Rounded.ArrowDropDown, contentDescription = "Select Voice Personality")
                }
            }

            DropdownMenu(
                expanded = voiceStudioExpanded,
                onDismissRequest = { voiceStudioExpanded = false }
            ) {
                com.example.types.VoicePersonalityRegistry.personalities.forEach { personality ->
                    val isSelected = personality.id == settings.selectedVoicePersonalityId
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(
                                    personality.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                )
                                Text(
                                    "${personality.description} (${personality.emotion})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        },
                        onClick = {
                            onSelectVoicePersonalityId(personality.id)
                            voiceStudioExpanded = false
                        }
                    )
                }
            }
        }

        OutlinedButton(
            onClick = onResetVoiceSettings,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth().testTag("reset_voice_settings_button")
        ) {
            Text("Reset Voice Studio Settings")
        }

        // 5 Selectable Female Voice Profiles
        Text("Mikasa Voice Profiles", style = MaterialTheme.typography.titleSmall)
        Text(
            text = "Choose one of Mikasa's 5 female voice profiles (saved automatically across restarts)",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            MikasaVoiceProfile.entries.forEach { profile ->
                val isSelected = settings.selectedVoiceProfile == profile
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.52f)
                    },
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectVoiceProfile(profile) }
                        .testTag("voice_profile_${profile.name.lowercase()}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.RecordVoiceOver,
                                contentDescription = null,
                                tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Column {
                                Text(
                                    text = profile.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = profile.subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            IconButton(
                                onClick = { onPreviewVoiceProfile(profile) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("preview_profile_${profile.name.lowercase()}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = "Preview ${profile.title}",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            if (isSelected) {
                                Button(
                                    onClick = { onSelectVoiceProfile(profile) },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("select_profile_${profile.name.lowercase()}")
                                ) {
                                    Text("Saved", style = MaterialTheme.typography.labelSmall)
                                }
                            } else {
                                OutlinedButton(
                                    onClick = { onSelectVoiceProfile(profile) },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("select_profile_${profile.name.lowercase()}")
                                ) {
                                    Text("Select", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Gemini Live Bidirectional Voice Toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text("Gemini Live Voice", style = MaterialTheme.typography.bodyLarge)
                }
                Text(
                    "Real-time voice chat via Gemini Live (falls back to on-device Voice & Speech offline)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = settings.geminiLiveEnabled,
                onCheckedChange = onGeminiLiveEnabledChange,
                modifier = Modifier.testTag("gemini_live_switch")
            )
        }

        // Language Selection
        Text("Language", style = MaterialTheme.typography.titleSmall)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            VoiceLanguage.entries.forEach { lang ->
                FilterChip(
                    selected = settings.voiceLanguage == lang,
                    onClick = { onVoiceLanguageChange(lang) },
                    label = { Text(lang.label, style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.testTag("language_chip_${lang.name.lowercase()}")
                )
            }
        }

        if (settings.voiceLanguage == VoiceLanguage.OTHER) {
            val selectedProfile = LanguageDetector.findProfileByTag(settings.preferredLanguageTag)
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("other_language_picker_card")
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Other Supported Languages",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        LanguageDetector.otherLanguageCatalog.forEach { profile ->
                            val isSelected = settings.preferredLanguageTag.equals(profile.localeTag, ignoreCase = true)
                            FilterChip(
                                selected = isSelected,
                                onClick = { onPreferredLanguageTagChange(profile.localeTag) },
                                label = {
                                    Text(
                                        "${profile.displayName} (${profile.nativeLabel})",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            )
                        }
                    }
                    if (selectedProfile != null) {
                        Text(
                            text = "Voice engine: ${selectedProfile.supportsSystemTtsHint}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // Speech Normalizer Toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text("Speech Normalizer", style = MaterialTheme.typography.bodyLarge)
                Text(
                    "Natural Hindi/Hinglish pronunciation & skip emojis/markdown/code",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = settings.speechNormalizerEnabled,
                onCheckedChange = onSpeechNormalizerChange,
                modifier = Modifier.testTag("speech_normalizer_switch")
            )
        }

        // System Voice (Android On-Device TTS) Selection & Active Voice Status
        Text("System Voice (Android On-Device TTS)", style = MaterialTheme.typography.titleSmall)
        val availableVoices = voiceRuntimeState.availableVoices
        val selectedVoiceDisplay = remember(availableVoices, settings.selectedVoiceId) {
            availableVoices.firstOrNull { it.id == settings.selectedVoiceId }?.displayName
                ?: if (availableVoices.isEmpty()) "System Default Voice" else "Auto Natural Female (${availableVoices.first().displayName})"
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(modifier = Modifier.weight(1f)) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = availableVoices.isNotEmpty()) {
                            voiceMenuExpanded = true
                        }
                        .testTag("voice_selector_dropdown")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = selectedVoiceDisplay,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1
                            )
                            Text(
                                text = "${availableVoices.size} system voice(s) detected • ${voiceRuntimeState.activeTtsStatusMessage}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.ArrowDropDown,
                            contentDescription = "Select voice"
                        )
                    }
                }

                DropdownMenu(
                    expanded = voiceMenuExpanded,
                    onDismissRequest = { voiceMenuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Auto Natural Female (Recommended)") },
                        onClick = {
                            onSelectVoiceId("")
                            voiceMenuExpanded = false
                        }
                    )
                    availableVoices.forEach { profile ->
                        DropdownMenuItem(
                            text = { Text("${profile.displayName} (${profile.localeTag})") },
                            onClick = {
                                onSelectVoiceId(profile.id)
                                voiceMenuExpanded = false
                            }
                        )
                    }
                }
            }

            IconButton(
                onClick = { onPreviewVoice(settings.selectedVoiceId) },
                modifier = Modifier.testTag("preview_voice_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Preview selected voice",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }

        // Speech Speed Presets (Slow / Normal / Fast) + Fine Slider
        Text("Speech Speed", style = MaterialTheme.typography.titleSmall)
        val currentPreset = SpeechSpeedPreset.fromRate(settings.speechSpeed)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SpeechSpeedPreset.entries.forEach { preset ->
                FilterChip(
                    selected = currentPreset == preset,
                    onClick = { onSpeechSpeedPresetChange(preset) },
                    label = { Text(preset.label) },
                    modifier = Modifier.testTag("speed_preset_${preset.name.lowercase()}")
                )
            }
        }
        val speedFormatted = String.format(Locale.US, "%.2fx", settings.speechSpeed)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Fine Rate", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(speedFormatted, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
        Slider(
            value = settings.speechSpeed,
            onValueChange = { onSpeechSpeedChange((it * 20).roundToInt() / 20f) },
            valueRange = 0.7f..1.5f
        )

        // Pitch Slider
        val pitchFormatted = String.format(Locale.US, "%.2f", settings.voicePitch)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Voice Pitch", style = MaterialTheme.typography.titleSmall)
            Text(pitchFormatted, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
        Slider(
            value = settings.voicePitch,
            onValueChange = { onPitchChange((it * 20).roundToInt() / 20f) },
            valueRange = 0.6f..1.4f
        )

        // Volume Slider
        val volumePercent = (settings.voiceVolume * 100).roundToInt()
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Voice Volume", style = MaterialTheme.typography.titleSmall)
            Text("$volumePercent%", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
        Slider(
            value = settings.voiceVolume,
            onValueChange = { onVolumeChange((it * 20).roundToInt() / 20f) },
            valueRange = 0.0f..1.0f
        )

        // Test Voice & Stop Speaking Action Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onTestVoice,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("test_voice_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Test Voice")
            }

            OutlinedButton(
                onClick = onStopSpeaking,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("stop_speaking_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Stop,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Stop Speaking")
            }
        }

        // Interactive Voice Test Card
        VoiceTestCard(
            voiceRuntimeState = voiceRuntimeState,
            onGenerateAndPlay = onRunTestMikasaVoice
        )

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

        // Auto Speak Toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text("Auto Speak", style = MaterialTheme.typography.bodyLarge)
                Text(
                    "Speak Gemini replies automatically (emojis & code filtered)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = settings.autoSpeak,
                onCheckedChange = onAutoSpeakChange,
                modifier = Modifier.testTag("auto_speak_switch")
            )
        }

        // Hands-Free Mode Toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.HeadsetMic,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text("Hands-Free Mode", style = MaterialTheme.typography.bodyLarge)
                }
                Text(
                    "Auto-listen after Mikasa finishes speaking in Voice Mode",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = settings.handsFreeMode,
                onCheckedChange = onHandsFreeChange,
                modifier = Modifier.testTag("hands_free_switch")
            )
        }

        // Interrupt Mikasa (Barge-In) Toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text("Interrupt Mikasa (Barge-In)", style = MaterialTheme.typography.bodyLarge)
                Text(
                    "Tap orb/mic or speak (on hardware AEC devices) while Mikasa speaks to interrupt immediately",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = settings.interruptMikasaEnabled,
                onCheckedChange = onInterruptMikasaChange,
                modifier = Modifier.testTag("interrupt_mikasa_switch")
            )
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

        // WAKE WORD ("Hey Mikasa") Card
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("wake_up_access_card")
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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Sensors,
                            contentDescription = null,
                            tint = if (voiceRuntimeState.isWakeWordActive) StatusEmerald else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Column {
                            Text(
                                text = "Wake Word (\"${settings.wakePhrase}\")",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Status: ${voiceRuntimeState.wakeWordStatus.label}",
                                style = MaterialTheme.typography.bodySmall,
                                color = when (voiceRuntimeState.wakeWordStatus) {
                                    WakeWordStatus.LISTENING, WakeWordStatus.TRIGGERED -> StatusEmerald
                                    WakeWordStatus.MIC_PERMISSION_DENIED -> StatusRose
                                    WakeWordStatus.PAUSED_SCREEN_LOCKED, WakeWordStatus.BATTERY_RESTRICTED -> StatusAmber
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            showWakePhraseEditor = !showWakePhraseEditor
                            onWakeWordSetupClick()
                        },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("wake_up_setup_button")
                    ) {
                        Text("Phrase", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelSmall)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("Wake Word Detection", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            if (settings.wakeWordEnabled) {
                                "Foreground Mic Service ON — speaks/routes only after \"${settings.wakePhrase}\""
                            } else {
                                "Off — tap mic button manually or turn ON"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.wakeWordEnabled,
                        onCheckedChange = onWakeWordEnabledChange,
                        modifier = Modifier.testTag("wake_word_enabled_switch")
                    )
                }

                // Sensitivity: Low / Medium / High
                val selectedLevel = WakeWordSensitivityLevel.fromScore(settings.wakeWordSensitivity)
                Text("Sensitivity: ${selectedLevel.label}", style = MaterialTheme.typography.titleSmall)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    WakeWordSensitivityLevel.entries.forEach { level ->
                        FilterChip(
                            selected = selectedLevel == level,
                            onClick = { onWakeWordSensitivityChange(level.score) },
                            label = { Text(level.label, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("wake_sensitivity_${level.name.lowercase()}")
                        )
                    }
                }

                val sensPercent = (settings.wakeWordSensitivity * 100).roundToInt()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Fine Threshold", style = MaterialTheme.typography.bodySmall)
                    Text("$sensPercent%", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
                Slider(
                    value = settings.wakeWordSensitivity,
                    onValueChange = { onWakeWordSensitivityChange((it * 20).roundToInt() / 20f) },
                    valueRange = 0.2f..1.0f,
                    modifier = Modifier.testTag("wake_sensitivity_slider")
                )

                // Live Runtime & Diagnostic Status Rows
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Mic: ${voiceRuntimeState.micPermission.label} • Pipeline: ${voiceRuntimeState.wakeMicState.label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (voiceRuntimeState.wakeWordDetailMessage.isNotBlank()) {
                            Text(
                                text = voiceRuntimeState.wakeWordDetailMessage,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (!voiceRuntimeState.isBatteryOptimizationIgnored) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.BatteryAlert,
                                contentDescription = null,
                                tint = StatusAmber,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Battery optimization may pause background wake listening.",
                                style = MaterialTheme.typography.labelSmall,
                                color = StatusAmber
                            )
                        }
                        TextButton(onClick = onOpenBatterySettings) {
                            Text("Battery", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                OutlinedButton(
                    onClick = onTestWakeWord,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("test_wake_word_button")
                ) {
                    Icon(Icons.Rounded.Sensors, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Test Wake Word")
                }

                if (showWakePhraseEditor) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = wakePhraseDraft,
                            onValueChange = { wakePhraseDraft = it },
                            label = { Text("Wake phrase") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                onWakePhraseChange(wakePhraseDraft)
                                showWakePhraseEditor = false
                            },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Save")
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VoiceTestCard(
    voiceRuntimeState: VoiceRuntimeState,
    onGenerateAndPlay: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var testSentence by remember {
        mutableStateOf("Hi Avinash, main Mikasa hoon. Kaise ho?")
    }
    val pronunciationSamples = remember {
        listOf(
            "Kaise ho? Main ready hoon.",
            "Sab theek hai, batao kya help karun?",
            "Main tumhari help karti hoon.",
            "Aap kaise hain?",
            "Hi! How can I help you today?"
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
                text = "Hindi / Hinglish / English Voice Samples",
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
                        Text("Speaking…")
                    } else {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Play Voice")
                    }
                }

                OutlinedButton(
                    onClick = {
                        val phrase = "Kaise ho? Sab theek hai. Main tumhari help karti hoon. Aap kaise hain?"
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
