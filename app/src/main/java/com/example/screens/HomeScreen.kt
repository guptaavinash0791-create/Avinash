package com.example.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.components.VoiceModeOverlay
import com.example.types.MessageRole
import com.example.types.VoiceSessionState
import com.example.viewmodel.MikasaViewModel
import kotlinx.coroutines.launch

object MikasaRoutes {
    const val HOME = "home"
    const val CHAT = "chat"
    const val SETTINGS = "settings"
    const val MEMORY = "memory"
    const val PERMISSIONS = "permissions"
    const val ROUTINES = "routines"
    const val STUDY_MODE = "study_mode"
    const val CODING_MODE = "coding_mode"
    const val CUSTOM_COMMANDS = "custom_commands"
    const val SMART_CONTROL = "smart_control"
    const val CAMERA_VISION = "camera_vision"
    const val DIAGNOSTICS = "diagnostics"
}

@Composable
fun HomeScreen(
    viewModel: MikasaViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    var showVoiceClearDialog by remember { mutableStateOf(false) }

    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val geminiDiagnostics by viewModel.geminiDiagnostics.collectAsStateWithLifecycle()
    val elevenLabsDiagnostics by viewModel.elevenLabsDiagnostics.collectAsStateWithLifecycle()
    val status by viewModel.status.collectAsStateWithLifecycle()
    val isStreaming by viewModel.isStreaming.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.isSpeaking.collectAsStateWithLifecycle()
    val voiceModeActive by viewModel.voiceModeActive.collectAsStateWithLifecycle()
    val voiceRuntimeState by viewModel.voiceRuntimeState.collectAsStateWithLifecycle()
    val inputText by viewModel.inputText.collectAsStateWithLifecycle()
    val pendingAttachmentUri by viewModel.pendingAttachmentUri.collectAsStateWithLifecycle()
    val suggestions by viewModel.smartSuggestions.collectAsStateWithLifecycle()
    val memories by viewModel.memories.collectAsStateWithLifecycle()
    val detailedPermissions by viewModel.detailedPermissions.collectAsStateWithLifecycle()
    val phonePermissionsDashboard by viewModel.phonePermissionsDashboard.collectAsStateWithLifecycle()
    val isAccessibilityEnabled by viewModel.isAccessibilityEnabled.collectAsStateWithLifecycle()
    val isNotificationAccessEnabled by viewModel.isNotificationAccessEnabled.collectAsStateWithLifecycle()
    val installedAppsCount by viewModel.installedAppsCount.collectAsStateWithLifecycle()
    val canWriteSettings by viewModel.canWriteSettings.collectAsStateWithLifecycle()
    val hasFlashlightHardware by viewModel.hasFlashlightHardware.collectAsStateWithLifecycle()
    val pendingConfirmation by viewModel.pendingConfirmation.collectAsStateWithLifecycle()
    val smartControlSnapshot by viewModel.smartControlSnapshot.collectAsStateWithLifecycle()

    // Phase 4 states
    val pendingMemoryConsent by viewModel.pendingMemoryConsent.collectAsStateWithLifecycle()
    val proactiveSuggestion by viewModel.proactiveSuggestion.collectAsStateWithLifecycle()
    val routines by viewModel.routines.collectAsStateWithLifecycle()
    val reminders by viewModel.reminders.collectAsStateWithLifecycle()
    val customCommands by viewModel.customCommands.collectAsStateWithLifecycle()
    val activeStudySession by viewModel.activeStudySession.collectAsStateWithLifecycle()
    val lastStudySummary by viewModel.lastStudySummary.collectAsStateWithLifecycle()
    val studyDifficulty by viewModel.studyDifficulty.collectAsStateWithLifecycle()
    val codingLanguage by viewModel.codingLanguage.collectAsStateWithLifecycle()
    val codingAction by viewModel.codingAction.collectAsStateWithLifecycle()
    val cameraVisionState by viewModel.cameraVisionState.collectAsStateWithLifecycle()
    val diagnosticsReport by viewModel.diagnosticsReport.collectAsStateWithLifecycle()
    val avatarSuccess by viewModel.avatarSuccess.collectAsStateWithLifecycle()
    val avatarError by viewModel.avatarError.collectAsStateWithLifecycle()

    val voiceOverlayMicLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.refreshPermissions(!granted)
        if (granted) {
            viewModel.startInAppVoiceInput()
        } else {
            coroutineScope.launch {
                snackbarHostState.showSnackbar("Microphone permission allow karo to Mikasa voice input use kar sake.")
            }
        }
    }

    fun handleVoiceOverlayMicTap() {
        if (voiceRuntimeState.sessionState == VoiceSessionState.LISTENING) {
            viewModel.stopVoiceListening()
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
                viewModel.interruptAndListen()
            } else {
                viewModel.startInAppVoiceInput()
            }
        } else {
            voiceOverlayMicLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    fun navigateToChat() {
        if (navController.currentDestination?.route != MikasaRoutes.CHAT) {
            navController.navigate(MikasaRoutes.CHAT) {
                launchSingleTop = true
            }
        }
    }

    val lastAssistantText = remember(messages) {
        messages.lastOrNull { it.role == MessageRole.ASSISTANT }?.content.orEmpty()
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(viewModel) {
        viewModel.uiEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.navigationEvents.collect { route ->
            if (navController.currentDestination?.route != route) {
                navController.navigate(route) {
                    launchSingleTop = true
                }
            }
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.routeRequests.collect { route ->
            if (navController.currentDestination?.route != route) {
                navController.navigate(route) {
                    launchSingleTop = true
                }
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        NavHost(
            navController = navController,
            startDestination = MikasaRoutes.HOME,
            enterTransition = { fadeIn(animationSpec = tween(200)) },
            exitTransition = { fadeOut(animationSpec = tween(180)) }
        ) {
            composable(MikasaRoutes.HOME) {
                MikasaDashboardScreen(
                    settings = settings,
                    geminiDiagnostics = geminiDiagnostics,
                    status = status,
                    voiceRuntimeState = voiceRuntimeState,
                    inputText = inputText,
                    suggestions = suggestions,
                    isAccessibilityEnabled = isAccessibilityEnabled,
                    pendingConfirmation = pendingConfirmation,
                    onInputTextChange = viewModel::onInputTextChange,
                    onSendAndOpenChat = {
                        viewModel.sendCurrentMessage()
                        navigateToChat()
                    },
                    onQuickPromptAndOpenChat = { prompt ->
                        viewModel.sendQuickPrompt(prompt)
                        navigateToChat()
                    },
                    onOpenChat = { navigateToChat() },
                    onOpenVoiceChat = { viewModel.openVoiceMode(startListening = false) },
                    onStartVoiceAndOpenVoiceChat = { viewModel.openVoiceMode(startListening = true) },
                    onOpenSettings = { navController.navigate(MikasaRoutes.SETTINGS) },
                    onOpenMemory = { navController.navigate(MikasaRoutes.MEMORY) },
                    onOpenPermissions = {
                        viewModel.refreshPermissions()
                        navController.navigate(MikasaRoutes.PERMISSIONS)
                    },
                    onOpenStudyMode = { navController.navigate(MikasaRoutes.STUDY_MODE) },
                    onOpenCodingMode = { navController.navigate(MikasaRoutes.CODING_MODE) },
                    onOpenRoutines = { navController.navigate(MikasaRoutes.ROUTINES) },
                    onOpenCustomCommands = { navController.navigate(MikasaRoutes.CUSTOM_COMMANDS) },
                    onOpenSmartControl = {
                        viewModel.refreshSmartControlSnapshot()
                        navController.navigate(MikasaRoutes.SMART_CONTROL)
                    },
                    onOpenCameraVision = {
                        viewModel.refreshCameraCapability()
                        navController.navigate(MikasaRoutes.CAMERA_VISION)
                    },
                    onOpenDiagnostics = {
                        viewModel.runSystemDiagnostics()
                        navController.navigate(MikasaRoutes.DIAGNOSTICS)
                    },
                    isCameraActive = cameraVisionState.isCameraActive,
                    isAvatarSuccess = avatarSuccess,
                    hasAvatarError = avatarError,
                    onOpenPermissionSettings = viewModel::openPermissionSettingsByName,
                    onConfirmAction = viewModel::confirmPendingAction,
                    onCancelAction = viewModel::cancelPendingAction,
                    onRefreshPermissions = viewModel::refreshPermissions,
                    onShowToast = { msg ->
                        coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
                    }
                )
            }

            composable(MikasaRoutes.CHAT) {
                ChatScreen(
                    messages = messages,
                    settings = settings,
                    geminiDiagnostics = geminiDiagnostics,
                    status = status,
                    isStreaming = isStreaming,
                    isSpeaking = isSpeaking,
                    voiceModeActive = voiceModeActive,
                    voiceRuntimeState = voiceRuntimeState,
                    inputText = inputText,
                    pendingAttachmentUri = pendingAttachmentUri,
                    suggestions = suggestions,
                    onBack = {
                        if (!navController.popBackStack()) {
                            navController.navigate(MikasaRoutes.HOME) {
                                launchSingleTop = true
                            }
                        }
                    },
                    onInputTextChange = viewModel::onInputTextChange,
                    onSetPendingAttachment = viewModel::setPendingAttachment,
                    onClearAttachment = viewModel::clearPendingAttachment,
                    onSendClick = viewModel::sendCurrentMessage,
                    onStopClick = viewModel::stopGeneration,
                    onSuggestionClick = viewModel::applySuggestion,
                    onRegenerate = viewModel::regenerateLastResponse,
                    onClearConversation = viewModel::clearConversation,
                    onSpeakMessage = viewModel::speakMessage,
                    onStopSpeaking = viewModel::stopSpeaking,
                    onToggleVoiceMode = { viewModel.openVoiceMode(startListening = false) },
                    onStartInAppVoiceInput = viewModel::startInAppVoiceInput,
                    onInterruptAndListen = viewModel::interruptAndListen,
                    onStopVoiceListening = viewModel::stopVoiceListening,
                    onShowToast = { msg ->
                        coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
                    },
                    onOpenSettings = { navController.navigate(MikasaRoutes.SETTINGS) },
                    onOpenMemory = { navController.navigate(MikasaRoutes.MEMORY) },
                    onOpenRoutines = { navController.navigate(MikasaRoutes.ROUTINES) },
                    onOpenStudyMode = { navController.navigate(MikasaRoutes.STUDY_MODE) },
                    onOpenCodingMode = { navController.navigate(MikasaRoutes.CODING_MODE) },
                    onOpenCustomCommands = { navController.navigate(MikasaRoutes.CUSTOM_COMMANDS) },
                    onRefreshPermissions = viewModel::refreshPermissions,
                    pendingConfirmation = pendingConfirmation,
                    onConfirmAction = viewModel::confirmPendingAction,
                    onCancelAction = viewModel::cancelPendingAction,
                    pendingMemoryConsent = pendingMemoryConsent,
                    onAcceptMemoryConsent = viewModel::acceptMemoryConsent,
                    onDismissMemoryConsent = viewModel::dismissMemoryConsent,
                    proactiveSuggestion = proactiveSuggestion,
                    onAcceptProactiveSuggestion = viewModel::acceptProactiveSuggestion,
                    onDismissProactiveSuggestion = viewModel::dismissProactiveSuggestion,
                    onOpenPermissionSettings = viewModel::openPermissionSettingsByName,
                    onGenerateImageTool = viewModel::prefillImageGenerationPrompt,
                    onOpenCameraVision = {
                        viewModel.refreshCameraCapability()
                        navController.navigate(MikasaRoutes.CAMERA_VISION)
                    },
                    isAccessibilityEnabled = isAccessibilityEnabled
                )
            }

            composable(MikasaRoutes.SETTINGS) {
                SettingsScreen(
                    settings = settings,
                    geminiDiagnostics = geminiDiagnostics,
                    voiceRuntimeState = voiceRuntimeState,
                    elevenLabsDiagnostics = elevenLabsDiagnostics,
                    onBack = { navController.popBackStack() },
                    onSaveApiKey = viewModel::saveGeminiApiKey,
                    onClearApiKey = viewModel::clearGeminiApiKey,
                    onTestGeminiConnection = viewModel::testGeminiConnection,
                    onModelChange = viewModel::updateModel,
                    onTemperatureChange = viewModel::updateTemperature,
                    onVoiceEnabledChange = viewModel::updateVoiceEnabled,
                    onVoiceProviderChange = viewModel::updateVoiceProvider,
                    onSaveElevenLabsKey = viewModel::saveElevenLabsApiKey,
                    onClearElevenLabsKey = viewModel::clearElevenLabsApiKey,
                    onTestElevenLabsConnection = viewModel::testElevenLabsConnection,
                    onRefreshElevenLabsVoices = viewModel::refreshElevenLabsVoices,
                    onSaveElevenLabsVoiceId = viewModel::saveElevenLabsVoiceId,
                    onPreviewElevenLabsVoice = viewModel::previewElevenLabsVoice,
                    onElevenLabsStabilityChange = viewModel::updateElevenLabsStability,
                    onElevenLabsSimilarityChange = viewModel::updateElevenLabsSimilarity,
                    onElevenLabsStyleChange = viewModel::updateElevenLabsStyle,
                    onSelectTtsEngine = viewModel::updateTtsEngine,
                    onSelectVoiceProfile = viewModel::selectVoiceProfile,
                    onPreviewVoiceProfile = viewModel::previewVoiceProfile,
                    onGeminiLiveEnabledChange = viewModel::updateGeminiLiveEnabled,
                    onRunTestMikasaVoice = viewModel::runTestMikasaVoice,
                    onVoiceLanguageChange = viewModel::updateVoiceLanguage,
                    onPreferredLanguageTagChange = viewModel::updatePreferredLanguageTag,
                    onSpeechNormalizerChange = viewModel::updateSpeechNormalizerEnabled,
                    onSelectVoiceId = viewModel::updateSelectedVoiceId,
                    onPreviewVoice = viewModel::previewVoice,
                    onSpeechSpeedPresetChange = viewModel::updateSpeechSpeedPreset,
                    onSpeechSpeedChange = viewModel::updateSpeechSpeed,
                    onPitchChange = viewModel::updateVoicePitch,
                    onVolumeChange = viewModel::updateVoiceVolume,
                    onAutoSpeakChange = viewModel::updateAutoSpeak,
                    onHandsFreeChange = viewModel::updateHandsFreeMode,
                    onInterruptMikasaChange = viewModel::updateInterruptMikasaEnabled,
                    onTestVoice = viewModel::testVoice,
                    onStopSpeaking = viewModel::stopSpeaking,
                    onWakeWordEnabledChange = viewModel::updateWakeWordEnabled,
                    onWakeWordSensitivityChange = viewModel::updateWakeWordSensitivity,
                    onWakePhraseChange = viewModel::updateWakePhrase,
                    onWakeWordSetupClick = { viewModel.requestWakeWordSetup() },
                    onTestWakeWord = viewModel::testWakeWord,
                    onOpenBatterySettings = viewModel::openBatteryOptimizationSettings,
                    onSelectVoicePersonalityId = viewModel::selectVoicePersonalityId,
                    onEmotionAwareVoiceChange = viewModel::updateEmotionAwareVoice,
                    onAutoVoiceSelectionChange = viewModel::updateAutoVoiceSelection,
                    onResetVoiceSettings = viewModel::resetVoiceSettings,
                    onPhoneAppControlChange = viewModel::updatePhoneAppControlEnabled,
                    onMediaControlChange = viewModel::updateMediaControlEnabled,
                    onCommandConfirmationChange = viewModel::updateCommandConfirmationEnabled,
                    isAccessibilityEnabled = isAccessibilityEnabled,
                    isNotificationAccessEnabled = isNotificationAccessEnabled,
                    installedAppsCount = installedAppsCount,
                    canWriteSettings = canWriteSettings,
                    hasFlashlightHardware = hasFlashlightHardware,
                    onOpenAccessibilitySettings = {
                        viewModel.openPermissionSettings(com.example.android.permissions.PermissionDomain.ACCESSIBILITY)
                    },
                    onOpenNotificationSettings = {
                        viewModel.openPermissionSettings(com.example.android.permissions.PermissionDomain.NOTIFICATIONS)
                    },
                    onRefreshPermissions = viewModel::refreshPermissions,
                    onDarkModeChange = viewModel::updateDarkMode,
                    onAccentThemeChange = viewModel::updateAccentTheme,
                    onAnimationsChange = viewModel::updateAnimationsEnabled,
                    onAssistantNameChange = viewModel::updateAssistantName,
                    onPreferredUserNameChange = viewModel::updatePreferredUserName,
                    onResponseStyleChange = viewModel::updateResponseStyle,
                    onMemoryEnabledChange = viewModel::updateMemoryEnabled,
                    onOpenMemory = { navController.navigate(MikasaRoutes.MEMORY) },
                    onExportMemories = viewModel::exportMemoriesToClipboard,
                    onOpenRoutines = { navController.navigate(MikasaRoutes.ROUTINES) },
                    onOpenStudyMode = { navController.navigate(MikasaRoutes.STUDY_MODE) },
                    onOpenCodingMode = { navController.navigate(MikasaRoutes.CODING_MODE) },
                    onOpenCustomCommands = { navController.navigate(MikasaRoutes.CUSTOM_COMMANDS) },
                    onOpenSmartControl = {
                        viewModel.refreshSmartControlSnapshot()
                        navController.navigate(MikasaRoutes.SMART_CONTROL)
                    },
                    onOpenPermissions = {
                        viewModel.refreshPermissions()
                        navController.navigate(MikasaRoutes.PERMISSIONS)
                    },
                    onOpenCameraVision = {
                        viewModel.refreshCameraCapability()
                        navController.navigate(MikasaRoutes.CAMERA_VISION)
                    },
                    onOpenDiagnostics = {
                        viewModel.runSystemDiagnostics()
                        navController.navigate(MikasaRoutes.DIAGNOSTICS)
                    },
                    onTestMicrophoneClick = viewModel::testMicrophoneDiagnostic,
                    onTestCameraClick = viewModel::testCameraDiagnostic
                )
            }

            composable(MikasaRoutes.MEMORY) {
                MemoryScreen(
                    memories = memories,
                    memoryEnabled = settings.memoryEnabled,
                    onBack = { navController.popBackStack() },
                    onToggleMemory = viewModel::updateMemoryEnabled,
                    onAddMemory = viewModel::addMemoryItem,
                    onUpdateMemory = viewModel::updateMemoryItem,
                    onRemoveMemory = viewModel::removeMemoryItem,
                    onClearMemories = viewModel::clearAllMemories,
                    onExportMemories = viewModel::exportMemoriesToClipboard
                )
            }

            composable(MikasaRoutes.ROUTINES) {
                RoutineScreen(
                    routines = routines,
                    reminders = reminders,
                    onBack = { navController.popBackStack() },
                    onCreateRoutine = viewModel::createRoutine,
                    onToggleRoutine = viewModel::toggleRoutine,
                    onDeleteRoutine = viewModel::deleteRoutine,
                    onRunRoutine = viewModel::runRoutine,
                    onCreateReminder = viewModel::createReminder,
                    onToggleReminder = viewModel::toggleReminderCompleted,
                    onDeleteReminder = viewModel::deleteReminder
                )
            }

            composable(MikasaRoutes.STUDY_MODE) {
                StudyModeScreen(
                    activeSession = activeStudySession,
                    lastSummary = lastStudySummary,
                    difficulty = studyDifficulty,
                    messages = messages,
                    isStreaming = isStreaming,
                    onBack = { navController.popBackStack() },
                    onSetDifficulty = viewModel::setStudyDifficulty,
                    onStartSession = viewModel::startStudySession,
                    onToggleGoal = viewModel::toggleStudyGoal,
                    onToggleFocusMode = viewModel::toggleStudyFocusMode,
                    onUpdateNotes = viewModel::updateStudyNotes,
                    onEndSession = viewModel::endStudySession,
                    onRunStudyTool = viewModel::runStudyToolPrompt
                )
            }

            composable(MikasaRoutes.CODING_MODE) {
                CodingModeScreen(
                    selectedLanguage = codingLanguage,
                    selectedAction = codingAction,
                    messages = messages,
                    isStreaming = isStreaming,
                    onBack = { navController.popBackStack() },
                    onSelectLanguage = viewModel::setCodingLanguage,
                    onSelectAction = viewModel::setCodingAction,
                    onRunCodingPrompt = viewModel::runCodingPrompt
                )
            }

            composable(MikasaRoutes.CUSTOM_COMMANDS) {
                CustomCommandsScreen(
                    commands = customCommands,
                    onBack = { navController.popBackStack() },
                    onAddCommand = viewModel::addCustomCommand,
                    onDeleteCommand = viewModel::deleteCustomCommand,
                    onRunCommand = { phrase ->
                        viewModel.runCustomCommandPhrase(phrase)
                        navController.navigate(MikasaRoutes.CHAT) {
                            popUpTo(MikasaRoutes.HOME) { inclusive = false }
                            launchSingleTop = true
                        }
                    }
                )
            }

            composable(MikasaRoutes.PERMISSIONS) {
                PermissionsScreen(
                    permissions = phonePermissionsDashboard.ifEmpty { detailedPermissions },
                    onBack = { navController.popBackStack() },
                    onRefreshPermissions = { viewModel.refreshPermissions() },
                    onOpenPermissionSettings = viewModel::openPermissionSettings,
                    onOpenPermissionItemSettings = viewModel::openPermissionSettingsForItem
                )
            }

            composable(MikasaRoutes.SMART_CONTROL) {
                SmartControlScreen(
                    snapshot = smartControlSnapshot,
                    phoneControlEnabled = settings.phoneAppControlEnabled,
                    pendingConfirmation = pendingConfirmation,
                    onBack = { navController.popBackStack() },
                    onRefresh = { viewModel.refreshSmartControlSnapshot() },
                    onLaunchApp = viewModel::launchAppFromControl,
                    onOpenSystemSettings = viewModel::openSystemSettingsFromControl,
                    onToggleFlashlight = viewModel::toggleFlashlightControl,
                    onAdjustBrightness = viewModel::adjustBrightnessControl,
                    onSetBrightnessPercent = viewModel::setBrightnessPercentControl,
                    onSetVolumePercent = viewModel::setVolumePercentControl,
                    onMuteVolume = viewModel::muteVolumeControl,
                    onOpenQuickSettings = viewModel::openQuickSettingsControl,
                    onOpenAccessibilitySettings = {
                        viewModel.openPermissionSettings(com.example.android.permissions.PermissionDomain.ACCESSIBILITY)
                    },
                    onOpenWriteSettings = {
                        viewModel.openPermissionSettings(com.example.android.permissions.PermissionDomain.WRITE_SETTINGS)
                    },
                    onOpenPermissionsCenter = {
                        viewModel.refreshPermissions()
                        navController.navigate(MikasaRoutes.PERMISSIONS)
                    },
                    onRunCommand = viewModel::runSmartControlCommand,
                    onConfirmAction = viewModel::confirmPendingAction,
                    onCancelAction = viewModel::cancelPendingAction
                )
            }

            composable(MikasaRoutes.CAMERA_VISION) {
                CameraVisionScreen(
                    cameraState = cameraVisionState,
                    assistantStatus = status,
                    voiceRuntimeState = voiceRuntimeState,
                    animationsEnabled = settings.animationsEnabled,
                    isSpeaking = isSpeaking,
                    cameraVisionService = viewModel.getCameraVisionService(),
                    onBack = {
                        viewModel.toggleCameraVision(false)
                        navController.popBackStack()
                    },
                    onToggleCamera = viewModel::toggleCameraVision,
                    onFlipLens = viewModel::flipCameraLens,
                    onToggleLiveObserve = viewModel::toggleCameraLiveObserve,
                    onCaptureAndAsk = viewModel::captureAndAskCamera,
                    onAutoFrameCaptured = viewModel::analyzeAutoCameraFrame,
                    onVoiceAskQuestion = viewModel::askCameraVoiceQuestion,
                    onSpeakResponse = viewModel::speakMessage,
                    onStopSpeaking = viewModel::stopSpeaking,
                    onRefreshCapability = viewModel::refreshCameraCapability
                )
            }

            composable(MikasaRoutes.DIAGNOSTICS) {
                DiagnosticsScreen(
                    report = diagnosticsReport,
                    onBack = { navController.popBackStack() },
                    onRunDiagnostics = viewModel::runSystemDiagnostics,
                    onFixAction = viewModel::handleDiagnosticFixAction
                )
            }
        }

        // Global Pastel Voice Chat Overlay (accessible from both Home Dashboard & Smart Chat)
        VoiceModeOverlay(
            visible = voiceModeActive,
            assistantName = settings.assistantName,
            runtimeState = voiceRuntimeState,
            handsFreeMode = settings.handsFreeMode,
            animationsEnabled = settings.animationsEnabled,
            lastAssistantReply = lastAssistantText,
            geminiLiveEnabled = settings.geminiLiveEnabled,
            onToggleGeminiLive = viewModel::updateGeminiLiveEnabled,
            onMicTap = { handleVoiceOverlayMicTap() },
            onStopListening = viewModel::stopVoiceListening,
            onStopSpeaking = viewModel::stopSpeaking,
            onPauseSpeaking = viewModel::pauseSpeaking,
            onResumeSpeaking = viewModel::resumeSpeaking,
            onRepeatLast = viewModel::repeatLastResponse,
            onClearConversation = { showVoiceClearDialog = true },
            onOpenVoiceSettings = {
                viewModel.closeVoiceMode()
                navController.navigate(MikasaRoutes.SETTINGS)
            },
            onOpenChat = {
                viewModel.closeVoiceMode()
                navigateToChat()
            },
            onInterruptAndListen = { handleVoiceOverlayMicTap() },
            onClose = viewModel::closeVoiceMode
        )

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 86.dp, start = 16.dp, end = 16.dp)
        )
    }

    if (showVoiceClearDialog) {
        AlertDialog(
            onDismissRequest = { showVoiceClearDialog = false },
            title = { Text("Clear conversation?") },
            text = {
                Text("Current chat messages clear ho jayenge. Saved memories Memory Center me safe rahengi.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showVoiceClearDialog = false
                        viewModel.clearConversation()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text("Clear")
                }
            },
            dismissButton = {
                TextButton(onClick = { showVoiceClearDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
