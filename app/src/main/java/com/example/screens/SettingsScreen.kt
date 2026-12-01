package com.example.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.components.VoiceSettingsSection
import com.example.types.AccentTheme
import com.example.types.AppSettings
import com.example.types.ElevenLabsDiagnostics
import com.example.types.GeminiConnectionDiagnostics
import com.example.types.GeminiConnectionStatus
import com.example.types.MicPermissionState
import com.example.types.MikasaVoiceProfile
import com.example.types.ResponseStyle
import com.example.types.SpeechSpeedPreset
import com.example.types.VoiceLanguage
import com.example.types.VoiceProviderType
import com.example.types.VoiceRuntimeState
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.StatusRose
import com.example.utils.Constants
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    geminiDiagnostics: GeminiConnectionDiagnostics,
    voiceRuntimeState: VoiceRuntimeState,
    elevenLabsDiagnostics: ElevenLabsDiagnostics = ElevenLabsDiagnostics(),
    onBack: () -> Unit,
    onSaveApiKey: (String) -> Unit,
    onClearApiKey: () -> Unit,
    onTestGeminiConnection: () -> Unit,
    onModelChange: (String) -> Unit,
    onTemperatureChange: (Float) -> Unit,
    onVoiceEnabledChange: (Boolean) -> Unit,
    onVoiceProviderChange: (VoiceProviderType) -> Unit = {},
    onSaveElevenLabsKey: (String) -> Unit = {},
    onClearElevenLabsKey: () -> Unit = {},
    onTestElevenLabsConnection: () -> Unit = {},
    onRefreshElevenLabsVoices: () -> Unit = {},
    onSaveElevenLabsVoiceId: (String, String) -> Unit = { _, _ -> },
    onPreviewElevenLabsVoice: (String, String) -> Unit = { _, _ -> },
    onElevenLabsStabilityChange: (Float) -> Unit = {},
    onElevenLabsSimilarityChange: (Float) -> Unit = {},
    onElevenLabsStyleChange: (Float) -> Unit = {},
    onSelectTtsEngine: (String) -> Unit = {},
    onSelectVoiceProfile: (MikasaVoiceProfile) -> Unit = {},
    onPreviewVoiceProfile: (MikasaVoiceProfile) -> Unit = {},
    onGeminiLiveEnabledChange: (Boolean) -> Unit = {},
    onRunTestMikasaVoice: (String) -> Unit = {},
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
    onStopSpeaking: () -> Unit = {},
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
    onPhoneAppControlChange: (Boolean) -> Unit = {},
    onMediaControlChange: (Boolean) -> Unit = {},
    onCommandConfirmationChange: (Boolean) -> Unit = {},
    isAccessibilityEnabled: Boolean = false,
    isNotificationAccessEnabled: Boolean = false,
    installedAppsCount: Int = 0,
    canWriteSettings: Boolean = false,
    hasFlashlightHardware: Boolean = true,
    onOpenAccessibilitySettings: () -> Unit = {},
    onOpenNotificationSettings: () -> Unit = {},
    onRefreshPermissions: (Boolean) -> Unit,
    onDarkModeChange: (Boolean) -> Unit,
    onAccentThemeChange: (AccentTheme) -> Unit,
    onAnimationsChange: (Boolean) -> Unit,
    onAssistantNameChange: (String) -> Unit,
    onPreferredUserNameChange: (String) -> Unit,
    onResponseStyleChange: (ResponseStyle) -> Unit,
    onMemoryEnabledChange: (Boolean) -> Unit,
    onOpenMemory: () -> Unit,
    onExportMemories: () -> Unit = {},
    onOpenRoutines: () -> Unit = {},
    onOpenStudyMode: () -> Unit = {},
    onOpenCodingMode: () -> Unit = {},
    onOpenCustomCommands: () -> Unit = {},
    onOpenSmartControl: () -> Unit = {},
    onOpenPermissions: () -> Unit,
    onOpenCameraVision: () -> Unit = {},
    onOpenDiagnostics: () -> Unit = {},
    onTestMicrophoneClick: () -> Unit = {},
    onTestCameraClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var apiKeyDraft by remember { mutableStateOf("") }
    var showApiKey by remember { mutableStateOf(false) }

    var assistantNameDraft by remember(settings.assistantName) {
        mutableStateOf(settings.assistantName)
    }
    var userNameDraft by remember(settings.preferredUserName) {
        mutableStateOf(settings.preferredUserName)
    }
    var showPrivacyDetails by remember { mutableStateOf(false) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                onRefreshPermissions(false)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        onRefreshPermissions(!granted)
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(id = R.string.settings_title),
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("settings_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(id = R.string.cd_back)
                        )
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
                .navigationBarsPadding()
                .testTag("settings_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 1. AI SECTION
            item {
                SettingsSectionCard(
                    title = "AI Brain",
                    icon = Icons.Rounded.AutoAwesome,
                    modifier = Modifier.widthIn(max = 680.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "AI Provider",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${settings.aiProvider.displayName} • ${settings.aiProvider.subtitle}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        val badgeColors = when (geminiDiagnostics.status) {
                            GeminiConnectionStatus.CONNECTED ->
                                StatusEmerald.copy(alpha = 0.16f) to StatusEmerald
                            GeminiConnectionStatus.VALIDATING ->
                                MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
                            GeminiConnectionStatus.NOT_CONFIGURED ->
                                MaterialTheme.colorScheme.surfaceContainerHigh to MaterialTheme.colorScheme.onSurfaceVariant
                            else ->
                                StatusRose.copy(alpha = 0.16f) to StatusRose
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = badgeColors.first
                        ) {
                            Text(
                                text = geminiDiagnostics.status.displayLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = badgeColors.second,
                                modifier = Modifier
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                                    .testTag("gemini_connection_badge")
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Key,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Gemini API Key",
                            style = MaterialTheme.typography.titleSmall
                        )
                    }

                    if (settings.hasApiKey) {
                        val isConnected = geminiDiagnostics.status == GeminiConnectionStatus.CONNECTED
                        val isValidating = geminiDiagnostics.status == GeminiConnectionStatus.VALIDATING
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = when {
                                    isConnected -> Icons.Rounded.CheckCircle
                                    isValidating -> Icons.Rounded.NetworkCheck
                                    else -> Icons.Rounded.WarningAmber
                                },
                                contentDescription = null,
                                tint = when {
                                    isConnected -> StatusEmerald
                                    isValidating -> MaterialTheme.colorScheme.primary
                                    else -> StatusAmber
                                },
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Saved (${settings.maskedApiKeyPreview}) • ${geminiDiagnostics.status.displayLabel}",
                                style = MaterialTheme.typography.bodySmall,
                                color = when {
                                    isConnected -> StatusEmerald
                                    isValidating -> MaterialTheme.colorScheme.primary
                                    else -> StatusAmber
                                }
                            )
                        }
                    } else {
                        Text(
                            text = "Not configured. Add your Gemini API key below (stored encrypted on-device).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    OutlinedTextField(
                        value = apiKeyDraft,
                        onValueChange = { apiKeyDraft = it },
                        label = { Text(if (settings.hasApiKey) "Update Gemini API Key" else "Enter Gemini API Key") },
                        placeholder = { Text("AIza...") },
                        singleLine = true,
                        visualTransformation = if (showApiKey) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        trailingIcon = {
                            IconButton(
                                onClick = { showApiKey = !showApiKey },
                                modifier = Modifier.testTag("toggle_api_key_visibility")
                            ) {
                                Icon(
                                    imageVector = if (showApiKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = if (showApiKey) "Hide API key" else "Show API key"
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("api_key_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                onSaveApiKey(apiKeyDraft)
                                apiKeyDraft = ""
                                showApiKey = false
                            },
                            enabled = apiKeyDraft.isNotBlank(),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("save_api_key_button")
                        ) {
                            Text(if (settings.hasApiKey) "Update Key" else "Save Key")
                        }

                        if (settings.hasApiKey) {
                            OutlinedButton(
                                onClick = onClearApiKey,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("clear_api_key_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Remove")
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = onTestGeminiConnection,
                        enabled = geminiDiagnostics.status != GeminiConnectionStatus.VALIDATING,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("test_gemini_connection_button")
                    ) {
                        if (geminiDiagnostics.status == GeminiConnectionStatus.VALIDATING) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Testing Gemini Connection…")
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.NetworkCheck,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Test Gemini Connection")
                        }
                    }

                    if (geminiDiagnostics.statusMessage.isNotBlank()) {
                        val isOk = geminiDiagnostics.status == GeminiConnectionStatus.CONNECTED
                        val isBusy = geminiDiagnostics.status == GeminiConnectionStatus.VALIDATING
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = when {
                                isOk -> StatusEmerald.copy(alpha = 0.12f)
                                isBusy -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                else -> StatusRose.copy(alpha = 0.12f)
                            },
                            border = BorderStroke(
                                1.dp,
                                when {
                                    isOk -> StatusEmerald.copy(alpha = 0.45f)
                                    isBusy -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                    else -> StatusRose.copy(alpha = 0.45f)
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("gemini_test_result_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = geminiDiagnostics.statusMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    color = when {
                                        isOk -> StatusEmerald
                                        isBusy -> MaterialTheme.colorScheme.onSurface
                                        else -> StatusRose
                                    }
                                )
                                if (!geminiDiagnostics.testResponsePreview.isNullOrBlank()) {
                                    Text(
                                        text = "Response: ${geminiDiagnostics.testResponsePreview}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Model",
                            style = MaterialTheme.typography.titleSmall
                        )
                        if (geminiDiagnostics.modelsFetchedFromApi) {
                            Text(
                                text = "${geminiDiagnostics.availableModels.size} verified",
                                style = MaterialTheme.typography.labelSmall,
                                color = StatusEmerald
                            )
                        }
                    }

                    if (geminiDiagnostics.modelsFetchedFromApi && !geminiDiagnostics.isSelectedModelAvailable) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = StatusAmber.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, StatusAmber.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ErrorOutline,
                                    contentDescription = null,
                                    tint = StatusAmber,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "${Constants.ERROR_MODEL_UNAVAILABLE_EN} (${settings.modelId})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    } else if (!geminiDiagnostics.modelsFetchedFromApi) {
                        Text(
                            text = "Tap \"Test Gemini Connection\" to fetch models available for your API key.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    val displayedModels = if (geminiDiagnostics.modelsFetchedFromApi) {
                        geminiDiagnostics.availableModels
                    } else {
                        Constants.GEMINI_MODELS
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        displayedModels.forEach { model ->
                            val selected = settings.modelId == model.id
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f)
                                },
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                                    }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onModelChange(model.id) }
                                    .testTag("model_option_${model.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = model.displayName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = model.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f)
                                    ) {
                                        Text(
                                            text = model.badge,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    val tempFormatted = String.format(Locale.US, "%.2f", settings.temperature)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Temperature (Creativity)",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = tempFormatted,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Slider(
                        value = settings.temperature,
                        onValueChange = { onTemperatureChange((it * 20).roundToInt() / 20f) },
                        valueRange = 0f..1f
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                    // Developer-Safe Diagnostics Summary (never exposes raw API key)
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("gemini_diagnostics_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Gemini Diagnostics",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            DiagnosticRow(
                                label = "Gemini Status",
                                value = when (geminiDiagnostics.status) {
                                    GeminiConnectionStatus.CONNECTED -> "Connected"
                                    GeminiConnectionStatus.VALIDATING -> "Validating…"
                                    GeminiConnectionStatus.NOT_CONFIGURED -> "Error (Not Configured)"
                                    else -> "Error (${geminiDiagnostics.status.displayLabel})"
                                }
                            )
                            DiagnosticRow(
                                label = "Selected Model",
                                value = geminiDiagnostics.selectedModel
                            )
                            DiagnosticRow(
                                label = "API Key",
                                value = if (geminiDiagnostics.apiKeyConfigured) {
                                    "Configured (${geminiDiagnostics.maskedKeyPreview}) • ${geminiDiagnostics.keySource.label}"
                                } else {
                                    "Missing"
                                }
                            )
                            DiagnosticRow(
                                label = "Last Request",
                                value = geminiDiagnostics.lastRequestStatus
                            )
                            DiagnosticRow(
                                label = "Last Error",
                                value = geminiDiagnostics.lastErrorCategory
                            )
                        }
                    }
                }
            }

            // 2. VOICE & SPEECH SECTION
            item {
                SettingsSectionCard(
                    title = "Voice & Speech",
                    icon = Icons.Rounded.RecordVoiceOver,
                    modifier = Modifier.widthIn(max = 680.dp)
                ) {
                    VoiceSettingsSection(
                        settings = settings,
                        voiceRuntimeState = voiceRuntimeState,
                        onVoiceEnabledChange = onVoiceEnabledChange,
                        onSelectTtsEngine = onSelectTtsEngine,
                        onSelectVoiceProfile = onSelectVoiceProfile,
                        onPreviewVoiceProfile = onPreviewVoiceProfile,
                        onGeminiLiveEnabledChange = onGeminiLiveEnabledChange,
                        onRunTestMikasaVoice = onRunTestMikasaVoice,
                        onStopSpeaking = onStopSpeaking,
                        onRequestMicPermission = {
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        },
                        onVoiceLanguageChange = onVoiceLanguageChange,
                        onPreferredLanguageTagChange = onPreferredLanguageTagChange,
                        onSpeechNormalizerChange = onSpeechNormalizerChange,
                        onSelectVoiceId = onSelectVoiceId,
                        onPreviewVoice = onPreviewVoice,
                        onSpeechSpeedPresetChange = onSpeechSpeedPresetChange,
                        onSpeechSpeedChange = onSpeechSpeedChange,
                        onPitchChange = onPitchChange,
                        onVolumeChange = onVolumeChange,
                        onAutoSpeakChange = onAutoSpeakChange,
                        onHandsFreeChange = onHandsFreeChange,
                        onInterruptMikasaChange = onInterruptMikasaChange,
                        onTestVoice = onTestVoice,
                        onWakeWordEnabledChange = onWakeWordEnabledChange,
                        onWakeWordSensitivityChange = onWakeWordSensitivityChange,
                        onWakePhraseChange = onWakePhraseChange,
                        onWakeWordSetupClick = onWakeWordSetupClick,
                        onTestWakeWord = onTestWakeWord,
                        onOpenBatterySettings = onOpenBatterySettings,
                        onSelectVoicePersonalityId = onSelectVoicePersonalityId,
                        onEmotionAwareVoiceChange = onEmotionAwareVoiceChange,
                        onAutoVoiceSelectionChange = onAutoVoiceSelectionChange,
                        onResetVoiceSettings = onResetVoiceSettings
                    )
                }
            }

            // 3. APPEARANCE SECTION
            item {
                SettingsSectionCard(
                    title = "Appearance",
                    icon = Icons.Rounded.Palette,
                    modifier = Modifier.widthIn(max = 680.dp)
                ) {
                    SettingsToggleRow(
                        title = "Dark Mode",
                        subtitle = "Switch between Pastel Lavender Light and Cosmic Dark",
                        checked = settings.darkMode,
                        onCheckedChange = onDarkModeChange
                    )

                    Text("Accent Theme", style = MaterialTheme.typography.titleSmall)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AccentTheme.entries.forEach { theme ->
                            FilterChip(
                                selected = settings.accentTheme == theme,
                                onClick = { onAccentThemeChange(theme) },
                                label = { Text(theme.label) }
                            )
                        }
                    }

                    SettingsToggleRow(
                        title = "Animations",
                        subtitle = "Avatar aura pulse and typing indicators",
                        checked = settings.animationsEnabled,
                        onCheckedChange = onAnimationsChange
                    )
                }
            }

            // 4. ASSISTANT SECTION
            item {
                SettingsSectionCard(
                    title = "Assistant Persona",
                    icon = Icons.Rounded.Person,
                    modifier = Modifier.widthIn(max = 680.dp)
                ) {
                    OutlinedTextField(
                        value = assistantNameDraft,
                        onValueChange = { assistantNameDraft = it },
                        label = { Text("Assistant Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = userNameDraft,
                        onValueChange = { userNameDraft = it },
                        label = { Text("Preferred User Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            onAssistantNameChange(assistantNameDraft)
                            onPreferredUserNameChange(userNameDraft)
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text("Save Persona")
                    }

                    Text("Response Style", style = MaterialTheme.typography.titleSmall)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ResponseStyle.entries.forEach { style ->
                            FilterChip(
                                selected = settings.responseStyle == style,
                                onClick = { onResponseStyleChange(style) },
                                label = { Text(style.label) }
                            )
                        }
                    }
                }
            }

            // 5. MEMORY SECTION
            item {
                SettingsSectionCard(
                    title = "Memory",
                    icon = Icons.Rounded.Memory,
                    modifier = Modifier.widthIn(max = 680.dp)
                ) {
                    SettingsToggleRow(
                        title = "Session Memory",
                        subtitle = "Remember non-sensitive preferences & study context",
                        checked = settings.memoryEnabled,
                        onCheckedChange = onMemoryEnabledChange
                    )
                    NavigationActionRow(
                        title = "Manage Memory",
                        subtitle = "Search, view, edit, pause, or delete saved memories",
                        onClick = onOpenMemory,
                        testTag = "manage_memory_row"
                    )
                    NavigationActionRow(
                        title = "Export Memories",
                        subtitle = "Copy saved memories to clipboard",
                        onClick = onExportMemories,
                        testTag = "export_memory_row"
                    )
                }
            }

            // 5B. PHASE 4 MODES & PRODUCTIVITY SECTION
            item {
                SettingsSectionCard(
                    title = "Modes & Routines",
                    icon = Icons.Rounded.AutoAwesome,
                    modifier = Modifier.widthIn(max = 680.dp)
                ) {
                    NavigationActionRow(
                        title = "Routines & Reminders",
                        subtitle = "Automate study schedules & manage reminders",
                        onClick = onOpenRoutines,
                        testTag = "settings_routines_row"
                    )
                    NavigationActionRow(
                        title = "Study Mode",
                        subtitle = "Focus sessions, notes, flashcards & quizzes",
                        onClick = onOpenStudyMode,
                        testTag = "settings_study_mode_row"
                    )
                    NavigationActionRow(
                        title = "Coding Mode",
                        subtitle = "Debug, refactor, optimize & convert code",
                        onClick = onOpenCodingMode,
                        testTag = "settings_coding_mode_row"
                    )
                    NavigationActionRow(
                        title = "Custom Commands",
                        subtitle = "Create trigger phrases like \"Study time\"",
                        onClick = onOpenCustomCommands,
                        testTag = "settings_custom_commands_row"
                    )
                }
            }

            // 6. PHONE & DEVICE CONTROLS SECTION
            item {
                SettingsSectionCard(
                    title = "Phone & Device Controls",
                    icon = Icons.Rounded.Security,
                    modifier = Modifier.widthIn(max = 680.dp)
                ) {
                    SettingsToggleRow(
                        title = "Phone & App Control",
                        subtitle = "App launch, Flashlight, Brightness, Touch/Swipe & Dialer handoff",
                        checked = settings.phoneAppControlEnabled,
                        onCheckedChange = onPhoneAppControlChange
                    )
                    SettingsToggleRow(
                        title = "Media Control",
                        subtitle = "Play, Pause, Next, Previous & Volume adjustments",
                        checked = settings.mediaControlEnabled,
                        onCheckedChange = onMediaControlChange
                    )
                    SettingsToggleRow(
                        title = "Command Confirmation",
                        subtitle = "Ask confirmation before Calls, Messages, Tap & Type",
                        checked = settings.commandConfirmationEnabled,
                        onCheckedChange = onCommandConfirmationChange
                    )
                    SettingsToggleRow(
                        title = "Speech Normalizer",
                        subtitle = "Context-aware Hindi/Hinglish pronunciation & pause smoothing",
                        checked = settings.speechNormalizerEnabled,
                        onCheckedChange = onSpeechNormalizerChange
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("device_control_status_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Device Control & Permissions Status",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            DiagnosticRow(
                                label = "Accessibility Service",
                                value = if (isAccessibilityEnabled) "Active" else "Inactive"
                            )
                            DiagnosticRow(
                                label = "Dynamic App Control",
                                value = if (settings.phoneAppControlEnabled) {
                                    "Active ($installedAppsCount launchable apps)"
                                } else {
                                    "Inactive"
                                }
                            )
                            DiagnosticRow(
                                label = "Media & Volume Control",
                                value = if (settings.mediaControlEnabled) "Active" else "Inactive"
                            )
                            DiagnosticRow(
                                label = "Microphone Permission",
                                value = if (voiceRuntimeState.micPermission == MicPermissionState.GRANTED) {
                                    "Granted"
                                } else {
                                    "Not Granted"
                                }
                            )
                            DiagnosticRow(
                                label = "Notification Listener",
                                value = if (isNotificationAccessEnabled) "Granted" else "Not Granted"
                            )
                            DiagnosticRow(
                                label = "Brightness (Modify Settings)",
                                value = if (canWriteSettings) "Granted" else "Not Granted"
                            )
                            DiagnosticRow(
                                label = "Flashlight Hardware",
                                value = if (hasFlashlightHardware) "Available" else "Unavailable"
                            )
                            DiagnosticRow(
                                label = "Primary Voice Engine",
                                value = if (voiceRuntimeState.isTtsAvailable) {
                                    "System Voice (${voiceRuntimeState.activeTtsVoiceName})"
                                } else {
                                    "Unavailable"
                                }
                            )
                            DiagnosticRow(
                                label = "Optional ElevenLabs",
                                value = if (settings.hasElevenLabsApiKey) {
                                    "${elevenLabsDiagnostics.status.displayLabel}${if (settings.elevenLabsActiveVoiceName.isNotBlank()) " (${settings.elevenLabsActiveVoiceName})" else ""}"
                                } else {
                                    "Disabled / Optional"
                                }
                            )
                        }
                    }

                    NavigationActionRow(
                        title = "Accessibility Status: ${if (isAccessibilityEnabled) "Active" else "Inactive"}",
                        subtitle = "Screen actions: Tap, Long Press, Scroll, Swipe, Back, Home, Recents, Focus, Type, Select, Labels",
                        onClick = onOpenAccessibilitySettings,
                        testTag = "settings_accessibility_status_row"
                    )
                    if (!isAccessibilityEnabled) {
                        Button(
                            onClick = onOpenAccessibilitySettings,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("enable_accessibility_button")
                        ) {
                            Text("Enable Accessibility")
                        }
                    } else {
                        OutlinedButton(
                            onClick = onOpenAccessibilitySettings,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("enable_accessibility_button")
                        ) {
                            Text("Manage Accessibility in System Settings")
                        }
                    }
                    NavigationActionRow(
                        title = "Notification Access Status: ${if (isNotificationAccessEnabled) "Granted" else "Not Granted"}",
                        subtitle = "Tap to manage user-authorized notification reading",
                        onClick = onOpenNotificationSettings,
                        testTag = "settings_notification_status_row"
                    )
                    NavigationActionRow(
                        title = "Smart Smartphone Control",
                        subtitle = "App Control, Screen Automation, Quick Settings, Flashlight, Volume, Brightness & Device Info",
                        onClick = onOpenSmartControl,
                        testTag = "smart_control_row"
                    )
                    NavigationActionRow(
                        title = "Phone Permissions",
                        subtitle = "Manage Microphone, Camera, Accessibility, Notifications, Battery & more",
                        onClick = onOpenPermissions,
                        testTag = "permissions_center_row"
                    )
                    NavigationActionRow(
                        title = "Camera Vision",
                        subtitle = "Live camera preview, frame capture & AI visual Q&A",
                        onClick = onOpenCameraVision,
                        testTag = "settings_camera_vision_row"
                    )
                    NavigationActionRow(
                        title = "System Diagnostics (13-Point Check)",
                        subtitle = "Verify Gemini API, Internet, Mic, STT, TTS, Camera, Wake Word & Permissions",
                        onClick = onOpenDiagnostics,
                        testTag = "settings_system_diagnostics_row"
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onTestMicrophoneClick,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("settings_test_mic_button")
                        ) {
                            Text("Test Microphone")
                        }
                        OutlinedButton(
                            onClick = onTestCameraClick,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("settings_test_camera_button")
                        ) {
                            Text("Test Camera")
                        }
                        OutlinedButton(
                            onClick = onOpenPermissions,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("settings_check_permissions_button")
                        ) {
                            Text("Check Permissions")
                        }
                    }
                }
            }

            // 7. ABOUT SECTION
            item {
                SettingsSectionCard(
                    title = "About",
                    icon = Icons.Rounded.Info,
                    modifier = Modifier.widthIn(max = 680.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Mikasa AI", style = MaterialTheme.typography.titleSmall)
                        Text(
                            Constants.APP_VERSION,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    NavigationActionRow(
                        title = "Privacy Information",
                        subtitle = if (showPrivacyDetails) "Tap to collapse" else "How API keys & local memory stay private",
                        onClick = { showPrivacyDetails = !showPrivacyDetails },
                        testTag = "privacy_info_row"
                    )
                    if (showPrivacyDetails) {
                        Text(
                            text = Constants.PRIVACY_SUMMARY,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.9f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            content()
        }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun NavigationActionRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.titleSmall)
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun DiagnosticRow(
    label: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
