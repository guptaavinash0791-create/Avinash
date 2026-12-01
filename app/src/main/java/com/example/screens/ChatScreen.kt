package com.example.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.EventRepeat
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.components.ChatInput
import com.example.components.ChatMessageItem
import com.example.components.GlassCircleIconButton
import com.example.components.MikasaAvatar
import com.example.components.PastelLavenderBackdrop
import com.example.components.SuggestionChips
import com.example.components.VoiceVisualizer
import com.example.domain.commands.PendingActionConfirmation
import com.example.types.AppSettings
import com.example.types.AssistantStatus
import com.example.types.GeminiConnectionDiagnostics
import com.example.types.GeminiConnectionStatus
import com.example.types.MemoryConsentProposal
import com.example.types.Message
import com.example.types.MessageRole
import com.example.types.ProactiveSuggestion
import com.example.types.VoiceRuntimeState
import com.example.types.VoiceSessionState
import com.example.ui.theme.StatusEmerald
import com.example.utils.Helpers
import com.example.utils.SmartSuggestion

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    messages: List<Message>,
    settings: AppSettings,
    geminiDiagnostics: GeminiConnectionDiagnostics,
    status: AssistantStatus,
    isStreaming: Boolean,
    isSpeaking: Boolean,
    voiceModeActive: Boolean,
    voiceRuntimeState: VoiceRuntimeState,
    inputText: String,
    pendingAttachmentUri: String? = null,
    suggestions: List<SmartSuggestion>,
    onBack: () -> Unit = {},
    onInputTextChange: (String) -> Unit,
    onSetPendingAttachment: (String?) -> Unit = {},
    onClearAttachment: () -> Unit = {},
    onSendClick: () -> Unit,
    onStopClick: () -> Unit,
    onSuggestionClick: (SmartSuggestion) -> Unit,
    onRegenerate: () -> Unit,
    onClearConversation: () -> Unit,
    onSpeakMessage: (String) -> Unit,
    onStopSpeaking: () -> Unit,
    onToggleVoiceMode: () -> Unit,
    onStartInAppVoiceInput: () -> Unit,
    onInterruptAndListen: (() -> Unit)? = null,
    onStopVoiceListening: () -> Unit,
    onShowToast: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenMemory: () -> Unit,
    onOpenRoutines: () -> Unit = {},
    onOpenStudyMode: () -> Unit = {},
    onOpenCodingMode: () -> Unit = {},
    onOpenCustomCommands: () -> Unit = {},
    onRefreshPermissions: (Boolean) -> Unit,
    pendingConfirmation: PendingActionConfirmation? = null,
    onConfirmAction: () -> Unit = {},
    onCancelAction: () -> Unit = {},
    pendingMemoryConsent: MemoryConsentProposal? = null,
    onAcceptMemoryConsent: () -> Unit = {},
    onDismissMemoryConsent: () -> Unit = {},
    proactiveSuggestion: ProactiveSuggestion? = null,
    onAcceptProactiveSuggestion: (ProactiveSuggestion) -> Unit = {},
    onDismissProactiveSuggestion: (String) -> Unit = {},
    onOpenPermissionSettings: (String) -> Unit = {},
    onGenerateImageTool: () -> Unit = {},
    onOpenCameraVision: () -> Unit = {},
    isAccessibilityEnabled: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val listState = rememberLazyListState()
    var showClearDialog by remember { mutableStateOf(false) }
    var showHeaderMenu by remember { mutableStateOf(false) }
    var showQuickActionsSheet by remember { mutableStateOf(false) }

    BackHandler {
        onBack()
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onSetPendingAttachment(uri.toString())
            onShowToast("Image ready to send with your message.")
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        onRefreshPermissions(!granted)
        if (granted) {
            onStartInAppVoiceInput()
        } else {
            onShowToast("Microphone permission allow karo to Mikasa voice input use kar sake.")
        }
    }

    fun handleMicTap() {
        if (voiceRuntimeState.sessionState == VoiceSessionState.LISTENING) {
            onStopVoiceListening()
            return
        }
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            val canInterrupt = settings.interruptMikasaEnabled && (
                voiceRuntimeState.sessionState == VoiceSessionState.SPEAKING ||
                    voiceRuntimeState.sessionState == VoiceSessionState.THINKING ||
                    voiceRuntimeState.sessionState == VoiceSessionState.PAUSED
                )
            if (canInterrupt) {
                (onInterruptAndListen ?: onStartInAppVoiceInput).invoke()
            } else {
                onStartInAppVoiceInput()
            }
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val lastAssistantId = remember(messages) {
        messages.lastOrNull { it.role == MessageRole.ASSISTANT }?.id
    }

    val lastContentLength = messages.lastOrNull()?.content?.length ?: 0
    LaunchedEffect(messages.size, lastContentLength) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    PastelLavenderBackdrop(
        animationsEnabled = settings.animationsEnabled,
        showPetals = true,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            // Minimal Pastel Top Bar matching Reference ("←  Smart Chat  🕒")
            SmartChatTopBar(
                status = status,
                hasMessages = messages.isNotEmpty(),
                showMenu = showHeaderMenu,
                onBackClick = onBack,
                onToggleMenu = { showHeaderMenu = !showHeaderMenu },
                onDismissMenu = { showHeaderMenu = false },
                onOpenVoiceChat = {
                    showHeaderMenu = false
                    onToggleVoiceMode()
                },
                onOpenMemory = {
                    showHeaderMenu = false
                    onOpenMemory()
                },
                onOpenStudyMode = {
                    showHeaderMenu = false
                    onOpenStudyMode()
                },
                onOpenCodingMode = {
                    showHeaderMenu = false
                    onOpenCodingMode()
                },
                onOpenRoutines = {
                    showHeaderMenu = false
                    onOpenRoutines()
                },
                onOpenCustomCommands = {
                    showHeaderMenu = false
                    onOpenCustomCommands()
                },
                onClearClick = {
                    showHeaderMenu = false
                    showClearDialog = true
                },
                onSettingsClick = {
                    showHeaderMenu = false
                    onOpenSettings()
                }
            )

            // Compact Live System Status Bar
            MikasaSystemStatusBar(
                settings = settings,
                geminiDiagnostics = geminiDiagnostics,
                voiceRuntimeState = voiceRuntimeState,
                isAccessibilityEnabled = isAccessibilityEnabled,
                onOpenSettings = onOpenSettings,
                onOpenAccessibility = { onOpenPermissionSettings("ACCESSIBILITY") },
                onOpenMemory = onOpenMemory
            )

            // Non-intrusive Gemini Setup / Connection Banner when not connected
            AnimatedVisibility(
                visible = geminiDiagnostics.status != GeminiConnectionStatus.CONNECTED &&
                    geminiDiagnostics.status != GeminiConnectionStatus.VALIDATING
            ) {
                ApiKeySetupBanner(
                    diagnostics = geminiDiagnostics,
                    onOpenSettings = onOpenSettings
                )
            }

            // Phase 4 Optional Memory Consent Card
            AnimatedVisibility(visible = pendingMemoryConsent != null) {
                pendingMemoryConsent?.let { consent ->
                    MemoryConsentBanner(
                        proposal = consent,
                        onSave = onAcceptMemoryConsent,
                        onNotNow = onDismissMemoryConsent
                    )
                }
            }

            // Phase 4 Sparse Proactive Suggestion Card
            AnimatedVisibility(visible = proactiveSuggestion != null) {
                proactiveSuggestion?.let { suggestion ->
                    ProactiveSuggestionBanner(
                        suggestion = suggestion,
                        onAccept = { onAcceptProactiveSuggestion(suggestion) },
                        onDismiss = { onDismissProactiveSuggestion(suggestion.id) }
                    )
                }
            }

            // Inline live listening banner when speaking from Smart Chat
            AnimatedVisibility(
                visible = !voiceModeActive && voiceRuntimeState.sessionState == VoiceSessionState.LISTENING
            ) {
                InlineListeningBanner(
                    partialTranscript = voiceRuntimeState.partialTranscript,
                    amplitude = voiceRuntimeState.audioAmplitude,
                    animationsEnabled = settings.animationsEnabled,
                    onStopListening = onStopVoiceListening
                )
            }

            // Center Conversation Area
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                if (messages.isEmpty()) {
                    MikasaWelcomeState(
                        assistantName = settings.assistantName,
                        userName = settings.preferredUserName,
                        status = status,
                        animationsEnabled = settings.animationsEnabled,
                        onQuickPrompt = { prompt ->
                            onInputTextChange(prompt)
                            onSendClick()
                        }
                    )
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("chat_messages_list"),
                        contentPadding = PaddingValues(vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(
                            items = messages,
                            key = { it.id }
                        ) { msg ->
                            ChatMessageItem(
                                message = msg,
                                assistantName = settings.assistantName,
                                isLastAssistantMessage = msg.id == lastAssistantId,
                                isAnyStreaming = isStreaming,
                                isSpeaking = isSpeaking,
                                animationsEnabled = settings.animationsEnabled,
                                onCopyMessage = { content ->
                                    Helpers.copyToClipboard(context, "Mikasa AI Reply", content)
                                    onShowToast("Response copied.")
                                },
                                onRegenerate = onRegenerate,
                                onSpeakMessage = onSpeakMessage,
                                onStopSpeaking = onStopSpeaking,
                                onOpenAiSettings = onOpenSettings,
                                onOpenPermissionSettings = onOpenPermissionSettings,
                                onHelpfulMessage = {
                                    onShowToast("Thanks! Marked helpful.")
                                }
                            )
                        }
                    }
                }
            }

            // Contextual Smart Suggestions
            SuggestionChips(
                suggestions = suggestions,
                onSuggestionClick = onSuggestionClick,
                modifier = Modifier.padding(top = 4.dp)
            )

            // Bottom Composer ("+  Ask me anything...  🎙️")
            ChatInput(
                text = inputText,
                isStreaming = isStreaming,
                isListening = voiceRuntimeState.sessionState == VoiceSessionState.LISTENING,
                voiceSessionState = voiceRuntimeState.sessionState,
                animationsEnabled = settings.animationsEnabled,
                voiceModeActive = voiceModeActive,
                pendingAttachmentUri = pendingAttachmentUri,
                onClearAttachment = onClearAttachment,
                onPlusClick = { showQuickActionsSheet = true },
                onTextChange = onInputTextChange,
                onSendClick = onSendClick,
                onStopClick = onStopClick,
                onMicClick = { handleMicTap() },
                onVoiceModeClick = onToggleVoiceMode
            )
        }
    }

    if (showQuickActionsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showQuickActionsSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Quick Tools & Attachments",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                QuickSheetRow(
                    title = "Generate Image",
                    subtitle = "Create artwork or wallpapers with Gemini",
                    icon = Icons.Rounded.AutoAwesome,
                    testTag = "chat_sheet_generate_image"
                ) {
                    showQuickActionsSheet = false
                    onGenerateImageTool()
                }
                QuickSheetRow(
                    title = "Attach Photo",
                    subtitle = "Pick an image using Android Photo Picker",
                    icon = Icons.Rounded.Image,
                    testTag = "chat_sheet_attach_photo"
                ) {
                    showQuickActionsSheet = false
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                }
                QuickSheetRow(
                    title = "Camera Vision (Live Look)",
                    subtitle = "Open live camera & ask Mikasa what she sees",
                    icon = Icons.Rounded.Videocam,
                    testTag = "chat_sheet_camera_vision"
                ) {
                    showQuickActionsSheet = false
                    onOpenCameraVision()
                }
                QuickSheetRow(
                    title = "Voice Chat Mode",
                    subtitle = "Hands-free live voice conversation with Mikasa",
                    icon = Icons.Rounded.GraphicEq,
                    testTag = "chat_sheet_voice_mode"
                ) {
                    showQuickActionsSheet = false
                    onToggleVoiceMode()
                }
                QuickSheetRow(
                    title = "Study Mode",
                    subtitle = "Focus timer, flashcards & quizzes",
                    icon = Icons.AutoMirrored.Rounded.MenuBook,
                    testTag = "quick_study_mode"
                ) {
                    showQuickActionsSheet = false
                    onOpenStudyMode()
                }
                QuickSheetRow(
                    title = "Coding Mode",
                    subtitle = "Debug, refactor & convert code",
                    icon = Icons.Rounded.Code,
                    testTag = "quick_coding_mode"
                ) {
                    showQuickActionsSheet = false
                    onOpenCodingMode()
                }
                QuickSheetRow(
                    title = "Routines & Reminders",
                    subtitle = "Daily study & assistant automation",
                    icon = Icons.Rounded.EventRepeat,
                    testTag = "quick_routines"
                ) {
                    showQuickActionsSheet = false
                    onOpenRoutines()
                }
                QuickSheetRow(
                    title = "Custom Commands",
                    subtitle = "Manage your custom voice phrases",
                    icon = Icons.Rounded.Bolt,
                    testTag = "quick_custom_commands"
                ) {
                    showQuickActionsSheet = false
                    onOpenCustomCommands()
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("Clear conversation?") },
            text = {
                Text("Current chat messages clear ho jayenge. Saved memories Memory Center me safe rahengi.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearDialog = false
                        onClearConversation()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text("Clear")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (pendingConfirmation != null) {
        AlertDialog(
            onDismissRequest = onCancelAction,
            title = { Text(pendingConfirmation.title) },
            text = { Text(pendingConfirmation.promptMessage) },
            confirmButton = {
                Button(
                    onClick = onConfirmAction,
                    modifier = Modifier.testTag("confirm_action_button")
                ) {
                    Text(pendingConfirmation.confirmLabel)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onCancelAction,
                    modifier = Modifier.testTag("cancel_action_button")
                ) {
                    Text(pendingConfirmation.cancelLabel)
                }
            }
        )
    }
}

@Composable
private fun SmartChatTopBar(
    status: AssistantStatus,
    hasMessages: Boolean,
    showMenu: Boolean,
    onBackClick: () -> Unit,
    onToggleMenu: () -> Unit,
    onDismissMenu: () -> Unit,
    onOpenVoiceChat: () -> Unit,
    onOpenMemory: () -> Unit,
    onOpenStudyMode: () -> Unit,
    onOpenCodingMode: () -> Unit,
    onOpenRoutines: () -> Unit,
    onOpenCustomCommands: () -> Unit,
    onClearClick: () -> Unit,
    onSettingsClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        GlassCircleIconButton(
            onClick = onBackClick,
            icon = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = stringResource(id = R.string.cd_back),
            testTag = "chat_back_button"
        )

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "Smart Chat",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.testTag("smart_chat_title")
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(
                            when (status) {
                                AssistantStatus.ONLINE -> StatusEmerald
                                AssistantStatus.THINKING, AssistantStatus.LISTENING, AssistantStatus.SPEAKING ->
                                    MaterialTheme.colorScheme.primary
                                AssistantStatus.API_KEY_MISSING ->
                                    MaterialTheme.colorScheme.error
                            }
                        )
                )
                Text(
                    text = status.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Box {
            GlassCircleIconButton(
                onClick = onToggleMenu,
                icon = Icons.Rounded.History,
                contentDescription = "Chat tools & history",
                testTag = "chat_tools_menu_button"
            )

            DropdownMenu(
                expanded = showMenu,
                onDismissRequest = onDismissMenu
            ) {
                DropdownMenuItem(
                    text = { Text("Voice Chat") },
                    leadingIcon = { Icon(Icons.Rounded.GraphicEq, contentDescription = null) },
                    onClick = onOpenVoiceChat
                )
                DropdownMenuItem(
                    text = { Text("Memory Center") },
                    leadingIcon = { Icon(Icons.Rounded.Memory, contentDescription = null) },
                    onClick = onOpenMemory,
                    modifier = Modifier.testTag("open_memory_button")
                )
                DropdownMenuItem(
                    text = { Text("Study Mode") },
                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.MenuBook, contentDescription = null) },
                    onClick = onOpenStudyMode
                )
                DropdownMenuItem(
                    text = { Text("Coding Mode") },
                    leadingIcon = { Icon(Icons.Rounded.Code, contentDescription = null) },
                    onClick = onOpenCodingMode
                )
                DropdownMenuItem(
                    text = { Text("Routines & Reminders") },
                    leadingIcon = { Icon(Icons.Rounded.EventRepeat, contentDescription = null) },
                    onClick = onOpenRoutines
                )
                DropdownMenuItem(
                    text = { Text("Custom Commands") },
                    leadingIcon = { Icon(Icons.Rounded.Bolt, contentDescription = null) },
                    onClick = onOpenCustomCommands
                )
                if (hasMessages) {
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text("Clear Chat") },
                        leadingIcon = { Icon(Icons.Rounded.DeleteSweep, contentDescription = null) },
                        onClick = onClearClick,
                        modifier = Modifier.testTag("clear_chat_button")
                    )
                }
                HorizontalDivider()
                DropdownMenuItem(
                    text = { Text("Settings") },
                    leadingIcon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
                    onClick = onSettingsClick,
                    modifier = Modifier.testTag("open_settings_button")
                )
            }
        }
    }
}

@Composable
private fun QuickSheetRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun InlineListeningBanner(
    partialTranscript: String,
    amplitude: Float,
    animationsEnabled: Boolean,
    onStopListening: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
        shadowElevation = 4.dp
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "I'm Listening You…",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                TextButton(onClick = onStopListening) {
                    Text("Done")
                }
            }
            VoiceVisualizer(
                sessionState = VoiceSessionState.LISTENING,
                audioAmplitude = amplitude,
                animationsEnabled = animationsEnabled,
                modifier = Modifier.height(34.dp)
            )
            if (partialTranscript.isNotBlank()) {
                Text(
                    text = "\"$partialTranscript\"",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun ApiKeySetupBanner(
    diagnostics: GeminiConnectionDiagnostics,
    onOpenSettings: () -> Unit
) {
    val message = when (diagnostics.status) {
        GeminiConnectionStatus.NOT_CONFIGURED -> "Gemini API key add karo to start chatting."
        GeminiConnectionStatus.INVALID_KEY -> "Gemini API key invalid hai. Settings me verify karo."
        GeminiConnectionStatus.MODEL_UNAVAILABLE -> "Selected Gemini model unavailable hai. Available model choose karo."
        GeminiConnectionStatus.QUOTA_ERROR -> "Gemini API quota temporarily unavailable hai."
        GeminiConnectionStatus.NETWORK_ERROR -> "Internet connection check karo."
        else -> diagnostics.statusMessage.ifBlank { "Gemini connection verify karne ke liye Settings open karo." }
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Key,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            TextButton(
                onClick = onOpenSettings,
                modifier = Modifier.testTag("banner_add_key_button")
            ) {
                Text(
                    if (diagnostics.status == GeminiConnectionStatus.NOT_CONFIGURED) "Setup Key" else "Check AI",
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun MikasaWelcomeState(
    assistantName: String,
    userName: String,
    status: AssistantStatus,
    animationsEnabled: Boolean,
    onQuickPrompt: (String) -> Unit
) {
    val cleanUser = userName.trim().ifBlank { "Avinash" }
    val starterPrompts = remember(cleanUser) {
        listOf(
            "Can you explain quantum computing in simple terms?",
            "Kotlin coroutines ko simple Hinglish me samjhao",
            "Mere liye ek 2-hour evening study plan bana do"
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("welcome_state"),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        item {
            MikasaAvatar(
                status = status,
                size = 104.dp,
                animationsEnabled = animationsEnabled
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Hey $cleanUser ✨",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Main $assistantName hoon — Hindi, English ya Hinglish me type karo ya voice me baat karo.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 360.dp)
            )
            Spacer(modifier = Modifier.height(20.dp))
        }

        items(starterPrompts) { prompt ->
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                border = BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
                ),
                shadowElevation = 3.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp)
                    .padding(vertical = 5.dp)
                    .clickable { onQuickPrompt(prompt) }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = prompt,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
internal fun MikasaSystemStatusBar(
    settings: AppSettings,
    geminiDiagnostics: GeminiConnectionDiagnostics,
    voiceRuntimeState: VoiceRuntimeState,
    isAccessibilityEnabled: Boolean,
    onOpenSettings: () -> Unit,
    onOpenAccessibility: () -> Unit,
    onOpenMemory: () -> Unit,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp)
) {
    val aiConnected = geminiDiagnostics.status == GeminiConnectionStatus.CONNECTED
    val mikasaOnline = settings.hasApiKey &&
        geminiDiagnostics.status != GeminiConnectionStatus.NETWORK_ERROR &&
        geminiDiagnostics.status != GeminiConnectionStatus.INVALID_KEY
    val voiceReady = settings.voiceEnabled &&
        voiceRuntimeState.sessionState != VoiceSessionState.ERROR &&
        voiceRuntimeState.isTtsAvailable

    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 2.dp)
            .testTag("mikasa_system_status_bar"),
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        item {
            CompactStatusPill(
                label = "Mikasa: ${if (mikasaOnline) "ONLINE" else "OFFLINE"}",
                isActive = mikasaOnline,
                onClick = onOpenSettings
            )
        }
        item {
            CompactStatusPill(
                label = "AI: ${if (aiConnected) "CONNECTED" else "CHECK"}",
                isActive = aiConnected,
                onClick = onOpenSettings
            )
        }
        item {
            CompactStatusPill(
                label = "Voice: ${if (voiceReady) "READY" else "OFF"}",
                isActive = voiceReady,
                onClick = onOpenSettings
            )
        }
        item {
            CompactStatusPill(
                label = "Wake Word: ${if (settings.wakeWordEnabled) "ON" else "OFF"}",
                isActive = settings.wakeWordEnabled,
                onClick = onOpenSettings
            )
        }
        item {
            CompactStatusPill(
                label = "Accessibility: ${if (isAccessibilityEnabled) "ENABLED" else "OFF"}",
                isActive = isAccessibilityEnabled,
                onClick = onOpenAccessibility
            )
        }
        item {
            CompactStatusPill(
                label = "Memory: ${if (settings.memoryEnabled) "ON" else "OFF"}",
                isActive = settings.memoryEnabled,
                onClick = onOpenMemory
            )
        }
    }
}

@Composable
private fun CompactStatusPill(
    label: String,
    isActive: Boolean,
    onClick: () -> Unit
) {
    val accent = if (isActive) {
        StatusEmerald
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.38f))
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = accent,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun MemoryConsentBanner(
    proposal: MemoryConsentProposal,
    onSave: () -> Unit,
    onNotNow: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .testTag("memory_consent_banner"),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.42f)),
        shadowElevation = 4.dp
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Memory,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = proposal.promptMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onNotNow,
                    modifier = Modifier.testTag("memory_consent_not_now")
                ) {
                    Text("Not Now")
                }
                Button(
                    onClick = onSave,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("memory_consent_save")
                ) {
                    Text("Save")
                }
            }
        }
    }
}

@Composable
private fun ProactiveSuggestionBanner(
    suggestion: ProactiveSuggestion,
    onAccept: () -> Unit,
    onDismiss: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .testTag("proactive_suggestion_banner"),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)),
        shadowElevation = 3.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = suggestion.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            OutlinedButton(
                onClick = onAccept,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("proactive_accept_button")
            ) {
                Text(suggestion.actionLabel, style = MaterialTheme.typography.labelSmall)
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("proactive_dismiss_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Dismiss suggestion",
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}
