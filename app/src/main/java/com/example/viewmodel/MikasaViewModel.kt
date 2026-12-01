package com.example.viewmodel

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.android.apps.AppLaunchOutcome
import com.example.android.apps.AppLauncherService
import com.example.android.apps.InstalledAppInfo
import com.example.android.apps.YouTubeService
import com.example.android.device.BrightnessOutcome
import com.example.android.device.BrightnessService
import com.example.android.device.DeviceInfoService
import com.example.android.device.FlashlightOutcome
import com.example.android.device.FlashlightService
import com.example.android.device.NetworkInfoService
import com.example.android.location.LocationService
import com.example.android.media.AudioStreamTarget
import com.example.android.media.MediaControlOutcome
import com.example.android.media.MediaControlService
import com.example.android.notifications.NotificationAccessManager
import com.example.android.permissions.AndroidPermissionManager
import com.example.android.permissions.DetailedPermissionItem
import com.example.android.permissions.PermissionDomain
import com.example.android.phone.PhoneActionService
import com.example.domain.commands.ActionConfirmationService
import com.example.domain.commands.CommandExecutor
import com.example.domain.commands.PendingActionConfirmation
import com.example.services.AIServiceRegistry
import com.example.services.CodingModeService
import com.example.services.CommandRouter
import com.example.services.ContextManager
import com.example.services.ConversationService
import com.example.services.CustomCommandService
import com.example.services.GeminiClient
import com.example.services.GeminiConnectionService
import com.example.services.GeminiKeyManager
import com.example.services.GeminiService
import com.example.services.PermissionService
import com.example.services.ReminderService
import com.example.services.RoutineRunOutcome
import com.example.services.RoutineService
import com.example.services.SessionMemoryService
import com.example.services.SettingsService
import com.example.services.SmartSuggestionEngine
import com.example.services.StudyModeService
import com.example.services.VoiceService
import com.example.types.AccentTheme
import com.example.types.AppPermissionItem
import com.example.types.AppSettings
import com.example.types.AssistantStatus
import com.example.types.CodingActionType
import com.example.types.CodingLanguage
import com.example.types.CustomCommandActionType
import com.example.types.CustomCommandItem
import com.example.types.ElevenLabsConnectionStatus
import com.example.types.ElevenLabsDiagnostics
import com.example.types.GeminiConnectionDiagnostics
import com.example.types.MemoryConsentProposal
import com.example.types.MemoryItem
import com.example.types.MemorySaveResult
import com.example.types.MemoryType
import com.example.types.Message
import com.example.types.MicPermissionState
import com.example.types.MikasaVoiceProfile
import com.example.types.ProactiveActionType
import com.example.types.ProactiveSuggestion
import com.example.types.ReminderItem
import com.example.types.ResponseStyle
import com.example.types.RoutineActionType
import com.example.types.RoutineItem
import com.example.types.RoutineTriggerType
import com.example.types.SpeechSpeedPreset
import com.example.types.StudyDifficulty
import com.example.types.StudySession
import com.example.types.StudySessionSummary
import com.example.types.StudyToolType
import com.example.types.VoiceLanguage
import com.example.types.VoiceProviderType
import com.example.types.VoiceRuntimeState
import com.example.types.VoiceSessionState
import com.example.utils.Helpers
import com.example.utils.SmartSuggestion
import com.example.managers.AccessibilityAutomationService
import com.example.managers.AccessibilityManager
import com.example.managers.AppLauncherManager
import com.example.managers.BatteryInformationManager
import com.example.managers.BrightnessManager
import com.example.managers.ConversationManager
import com.example.managers.DeviceInformationManager
import com.example.managers.FlashlightManager
import com.example.managers.GeminiManager
import com.example.managers.MikasaAnimationController
import com.example.managers.NetworkInformationManager
import com.example.managers.PermissionManager
import com.example.managers.PhoneControlManager
import com.example.managers.QuickSettingTarget
import com.example.managers.QuickSettingsManager
import com.example.managers.QuickSettingsOutcome
import com.example.managers.SmartphoneControlManager
import com.example.managers.SmartphoneControlSnapshot
import com.example.managers.StorageInformationManager
import com.example.managers.VoiceCommandRouter
import com.example.managers.VoiceManager
import com.example.managers.VolumeManager
import com.example.managers.WakeWordManager
import androidx.camera.core.ImageCapture
import com.example.services.CameraVisionService
import com.example.services.CameraVisionState
import com.example.services.DiagnosticFixAction
import com.example.services.DiagnosticStatus
import com.example.services.DiagnosticsReport
import com.example.services.DiagnosticsService
import com.example.services.ImagePreprocessResult
import com.example.services.ImagePreprocessor
import com.example.services.NetworkMonitor
import com.example.types.CommandExecutionResult
import com.example.types.WakeMicState
import com.example.utils.MikasaError
import com.example.utils.MikasaErrorCategory
import com.example.utils.MikasaLogger
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

class MikasaViewModel(application: Application) : AndroidViewModel(application) {

    private val settingsService = SettingsService(application)
    private val memoryService = SessionMemoryService(application)
    private val reminderService = ReminderService(application)
    private val routineService = RoutineService(application)
    private val customCommandService = CustomCommandService(application)
    private val studyModeService = StudyModeService()
    private val codingModeService = CodingModeService()
    private val smartSuggestionEngine = SmartSuggestionEngine()

    private val networkMonitor = NetworkMonitor(application)
    private val imagePreprocessor = ImagePreprocessor(application)
    private val cameraVisionService = CameraVisionService(application, imagePreprocessor)

    private val geminiClient = GeminiClient(
        isNetworkAvailable = { networkMonitor.checkOnlineNow() }
    )
    private val geminiService = GeminiService(
        geminiClient = geminiClient,
        isNetworkAvailable = { networkMonitor.checkOnlineNow() }
    )
    private val aiRegistry = AIServiceRegistry(listOf(geminiService))
    private val geminiConnectionService = GeminiConnectionService(
        geminiClient = geminiClient,
        resolveKey = { settingsService.resolveActiveApiKey() },
        getSelectedModel = { settingsService.settings.value.modelId }
    )
    private val androidPermissionManager = AndroidPermissionManager(application)
    private val appLauncherService = AppLauncherService(application)
    private val youTubeService = YouTubeService(application, appLauncherService)
    private val mediaControlService = MediaControlService(application)
    private val locationService = LocationService(application, androidPermissionManager)
    private val notificationAccessManager = NotificationAccessManager(androidPermissionManager)
    private val flashlightService = FlashlightService(application)
    private val brightnessService = BrightnessService(application)
    private val networkInfoService = NetworkInfoService(application)
    private val deviceInfoService = DeviceInfoService(application)
    private val phoneActionService = PhoneActionService(application)
    private val quickSettingsManager = QuickSettingsManager(application, androidPermissionManager)
    private val contextManager = ContextManager()
    private val actionConfirmationService = ActionConfirmationService()
    private val commandExecutor = CommandExecutor(
        permissionManager = androidPermissionManager,
        appLauncherService = appLauncherService,
        youTubeService = youTubeService,
        mediaControlService = mediaControlService,
        locationService = locationService,
        notificationAccessManager = notificationAccessManager,
        confirmationService = actionConfirmationService,
        memoryService = memoryService,
        reminderService = reminderService,
        routineService = routineService,
        customCommandService = customCommandService,
        studyModeService = studyModeService,
        isMemoryEnabledProvider = { settingsService.settings.value.memoryEnabled },
        flashlightService = flashlightService,
        brightnessService = brightnessService,
        networkInfoService = networkInfoService,
        deviceInfoService = deviceInfoService,
        phoneActionService = phoneActionService,
        contextManager = contextManager,
        quickSettingsManager = quickSettingsManager,
        isPhoneControlEnabledProvider = { settingsService.settings.value.phoneAppControlEnabled },
        isMediaControlEnabledProvider = { settingsService.settings.value.mediaControlEnabled },
        isConfirmationEnabledProvider = { settingsService.settings.value.commandConfirmationEnabled },
        preferredUserNameProvider = { settingsService.settings.value.preferredUserName },
        onWakeWordToggleRequested = { enable ->
            updateWakeWordEnabled(enable)
            if (enable) "Wake word \"Hey Mikasa\" active karne ki koshish kar rahi hoon." else "Wake word band kar diya hai."
        },
        onCameraAnalyzeRequested = { question ->
            cameraVisionService.setPendingQuestion(question)
        }
    )
    private val commandRouter = CommandRouter(
        commandExecutor = commandExecutor,
        customCommandService = customCommandService,
        contextManager = contextManager
    )
    private val voiceService = VoiceService(
        context = application,
        resolveElevenLabsKey = { settingsService.getDecryptedElevenLabsApiKey() }
    )
    private val permissionService = PermissionService(application)

    private val conversationService = ConversationService(
        context = application,
        aiServiceRegistry = aiRegistry,
        settingsService = settingsService,
        memoryService = memoryService,
        commandRouter = commandRouter,
        voiceService = voiceService,
        geminiConnectionService = geminiConnectionService,
        smartSuggestionEngine = smartSuggestionEngine,
        contextManager = contextManager,
        geminiClient = geminiClient,
        imagePreprocessor = imagePreprocessor,
        isCameraActiveProvider = { cameraVisionService.state.value.isCameraActive }
    )

    private val diagnosticsService = DiagnosticsService(
        context = application,
        permissionManager = androidPermissionManager,
        appLauncherService = appLauncherService,
        networkMonitor = networkMonitor,
        cameraVisionService = cameraVisionService
    )

    // Modular Manager Layer
    val wakeWordManager = WakeWordManager(voiceService.wakeWordService)
    val voiceManager = VoiceManager(voiceService = voiceService, wakeWordManager = wakeWordManager)
    val geminiManager = GeminiManager(geminiClient, geminiService, geminiConnectionService)
    val conversationManager = ConversationManager(conversationService)
    val permissionManager = PermissionManager(androidPermissionManager)
    val accessibilityManager = AccessibilityManager(androidPermissionManager)
    val appLauncherManager = AppLauncherManager(appLauncherService)
    val accessibilityAutomationService = AccessibilityAutomationService(androidPermissionManager)
    val flashlightManager = FlashlightManager(flashlightService)
    val volumeManager = VolumeManager(mediaControlService)
    val brightnessManager = BrightnessManager(brightnessService)
    val batteryInformationManager = BatteryInformationManager(deviceInfoService)
    val storageInformationManager = StorageInformationManager(deviceInfoService)
    val networkInformationManager = NetworkInformationManager(networkInfoService)
    val deviceInformationManager = DeviceInformationManager(deviceInfoService)
    val smartphoneControlManager = SmartphoneControlManager(
        appLauncherManager = appLauncherManager,
        accessibilityAutomation = accessibilityAutomationService,
        quickSettingsManager = quickSettingsManager,
        flashlightManager = flashlightManager,
        volumeManager = volumeManager,
        brightnessManager = brightnessManager,
        batteryInformationManager = batteryInformationManager,
        storageInformationManager = storageInformationManager,
        networkInformationManager = networkInformationManager,
        deviceInformationManager = deviceInformationManager,
        permissionManager = permissionManager
    )
    val voiceCommandRouter = VoiceCommandRouter(commandRouter)
    val phoneControlManager = PhoneControlManager(
        appLauncherService = appLauncherService,
        youTubeService = youTubeService,
        mediaControlService = mediaControlService,
        flashlightService = flashlightService,
        brightnessService = brightnessService,
        phoneActionService = phoneActionService,
        networkInfoService = networkInfoService,
        deviceInfoService = deviceInfoService
    )
    val animationController = MikasaAnimationController()

    val messages: StateFlow<List<Message>> = conversationService.messages
    val isStreaming: StateFlow<Boolean> = conversationService.isStreaming
    val status: StateFlow<AssistantStatus> = conversationService.status
    val smartSuggestions: StateFlow<List<SmartSuggestion>> = conversationService.smartSuggestions
    val pendingMemoryConsent: StateFlow<MemoryConsentProposal?> = conversationService.pendingMemoryConsent
    val proactiveSuggestion: StateFlow<ProactiveSuggestion?> = conversationService.proactiveSuggestion
    val navigationEvents: SharedFlow<String> = conversationService.navigationEvents

    val settings: StateFlow<AppSettings> = settingsService.settings
    val geminiDiagnostics: StateFlow<GeminiConnectionDiagnostics> = geminiConnectionService.diagnostics
    val elevenLabsDiagnostics: StateFlow<ElevenLabsDiagnostics> = voiceService.elevenLabsDiagnostics
    val memories: StateFlow<List<MemoryItem>> = memoryService.memories
    val reminders: StateFlow<List<ReminderItem>> = reminderService.reminders
    val routines: StateFlow<List<RoutineItem>> = routineService.routines
    val customCommands: StateFlow<List<CustomCommandItem>> = customCommandService.commands
    val activeStudySession: StateFlow<StudySession?> = studyModeService.activeSession
    val lastStudySummary: StateFlow<StudySessionSummary?> = studyModeService.lastSummary
    val studyDifficulty: StateFlow<StudyDifficulty> = studyModeService.difficulty
    val codingLanguage: StateFlow<CodingLanguage> = codingModeService.selectedLanguage
    val codingAction: StateFlow<CodingActionType> = codingModeService.selectedAction

    val isSpeaking: StateFlow<Boolean> = voiceService.isSpeaking
    val voiceRuntimeState: StateFlow<VoiceRuntimeState> = voiceService.runtimeState
    val pendingConfirmation: StateFlow<PendingActionConfirmation?> = actionConfirmationService.pendingConfirmation
    val cameraVisionState: StateFlow<CameraVisionState> = cameraVisionService.state

    private val _diagnosticsReport = MutableStateFlow(DiagnosticsReport())
    val diagnosticsReport: StateFlow<DiagnosticsReport> = _diagnosticsReport.asStateFlow()

    private val _avatarSuccess = MutableStateFlow(false)
    val avatarSuccess: StateFlow<Boolean> = _avatarSuccess.asStateFlow()

    private val _avatarError = MutableStateFlow(false)
    val avatarError: StateFlow<Boolean> = _avatarError.asStateFlow()

    private var avatarPulseJob: Job? = null

    private var initialStartupValidationDone = false
    private var initialWakeWordSyncDone = false
    private var lastEmittedFallbackNotice: String? = null
    private val wakeTurnInFlight = AtomicBoolean(false)

    private val _inputText = MutableStateFlow("")
    val inputText: StateFlow<String> = _inputText.asStateFlow()

    private val _voiceModeActive = MutableStateFlow(false)
    val voiceModeActive: StateFlow<Boolean> = _voiceModeActive.asStateFlow()

    private val _permissions = MutableStateFlow(
        runCatching { permissionService.getPermissionsOverview() }.getOrDefault(emptyList())
    )
    val permissions: StateFlow<List<AppPermissionItem>> = _permissions.asStateFlow()

    private val _detailedPermissions = MutableStateFlow(
        runCatching { androidPermissionManager.getAllPermissionsOverview() }.getOrDefault(emptyList())
    )
    val detailedPermissions: StateFlow<List<DetailedPermissionItem>> = _detailedPermissions.asStateFlow()

    private val _phonePermissionsDashboard = MutableStateFlow(
        runCatching { permissionManager.getPhonePermissionsDashboard() }.getOrDefault(emptyList())
    )
    val phonePermissionsDashboard: StateFlow<List<DetailedPermissionItem>> = _phonePermissionsDashboard.asStateFlow()

    private val _isAccessibilityEnabled = MutableStateFlow(
        runCatching { androidPermissionManager.isAccessibilityServiceEnabled() }.getOrDefault(false)
    )
    val isAccessibilityEnabled: StateFlow<Boolean> = _isAccessibilityEnabled.asStateFlow()

    private val _isNotificationAccessEnabled = MutableStateFlow(
        runCatching { androidPermissionManager.isNotificationAccessEnabled() }.getOrDefault(false)
    )
    val isNotificationAccessEnabled: StateFlow<Boolean> = _isNotificationAccessEnabled.asStateFlow()

    private val _installedAppsCount = MutableStateFlow(
        runCatching { appLauncherService.getInstalledLaunchableApps().size }.getOrDefault(0)
    )
    val installedAppsCount: StateFlow<Int> = _installedAppsCount.asStateFlow()

    private val _canWriteSettings = MutableStateFlow(
        runCatching { brightnessService.canWriteSettings() }.getOrDefault(false)
    )
    val canWriteSettings: StateFlow<Boolean> = _canWriteSettings.asStateFlow()

    private val _hasFlashlightHardware = MutableStateFlow(
        runCatching { flashlightService.hasFlashHardware() }.getOrDefault(false)
    )
    val hasFlashlightHardware: StateFlow<Boolean> = _hasFlashlightHardware.asStateFlow()

    private val _smartControlSnapshot = MutableStateFlow(
        runCatching { smartphoneControlManager.captureSnapshot() }.getOrElse { SmartphoneControlSnapshot() }
    )
    val smartControlSnapshot: StateFlow<SmartphoneControlSnapshot> = _smartControlSnapshot.asStateFlow()

    private val _uiEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val uiEvents: SharedFlow<String> = _uiEvents.asSharedFlow()

    private val _routeRequests = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val routeRequests: SharedFlow<String> = _routeRequests.asSharedFlow()

    private val _pendingAttachmentUri = MutableStateFlow<String?>(null)
    val pendingAttachmentUri: StateFlow<String?> = _pendingAttachmentUri.asStateFlow()

    init {
        viewModelScope.launch {
            settingsService.settings.collect { loaded ->
                runCatching { geminiConnectionService.refreshKeyPresenceOnly() }
                runCatching { voiceService.refreshElevenLabsKeyPresence(loaded.hasElevenLabsApiKey) }
                if (!initialStartupValidationDone && loaded.hasApiKey) {
                    initialStartupValidationDone = true
                    runCatching { geminiConnectionService.testConnection() }
                }
                if (!initialWakeWordSyncDone) {
                    initialWakeWordSyncDone = true
                    if (loaded.wakeWordEnabled && loaded.voiceEnabled) {
                        runCatching { voiceService.startWakeWordListening(loaded.toVoiceSettings()) }
                    }
                }
            }
        }
        viewModelScope.launch {
            voiceService.runtimeState.collect { rt ->
                val notice = rt.fallbackNotice
                if (!notice.isNullOrBlank() && notice != lastEmittedFallbackNotice) {
                    lastEmittedFallbackNotice = notice
                    _uiEvents.tryEmit(notice)
                } else if (notice.isNullOrBlank()) {
                    lastEmittedFallbackNotice = null
                }
            }
        }
        viewModelScope.launch {
            voiceService.wakeWordTriggers.collect { detectedTranscript ->
                handleWakeWordTriggered(detectedTranscript)
            }
        }
        viewModelScope.launch {
            flashlightService.isTorchEnabled.drop(1).collect {
                refreshSmartControlSnapshot()
            }
        }
        voiceService.setOnBargeInListener {
            if (settings.value.interruptMikasaEnabled && !isStreaming.value) {
                viewModelScope.launch {
                    interruptAndListen()
                }
            } else if (settings.value.interruptMikasaEnabled) {
                viewModelScope.launch {
                    interruptAndListen()
                }
            }
        }
    }

    private fun handleWakeWordTriggered(detectedTranscript: String) {
        val currentSettings = settings.value
        if (!currentSettings.voiceEnabled || isStreaming.value) return
        if (!wakeTurnInFlight.compareAndSet(false, true)) return

        val trailingCommand = wakeWordManager.extractTrailingCommand(
            transcript = detectedTranscript,
            wakePhrase = currentSettings.wakePhrase
        )

        if (trailingCommand.isNotBlank()) {
            wakeWordManager.reportMicState(WakeMicState.WAKE_WORD_DETECTED)
            _uiEvents.tryEmit("Hey Mikasa: $trailingCommand")
            wakeWordManager.reportMicState(WakeMicState.PROCESSING)
            conversationService.sendMessage(
                rawText = trailingCommand,
                forceSpeakResponse = true,
                onVoiceTurnComplete = {
                    wakeTurnInFlight.set(false)
                    voiceService.resumeWakeWordAfterTurn()
                }
            )
            return
        }

        // Pure wake phrase ("Hey Mikasa"): animate awake -> speak "Haan <user>, bolo." -> command listening
        _uiEvents.tryEmit("Hey Mikasa detected!")
        voiceManager.speakWakeAcknowledgement(
            preferredUserName = currentSettings.preferredUserName,
            voiceSettings = currentSettings.toVoiceSettings(),
            onReadyForCommand = {
                val micState = voiceService.refreshMicPermission()
                if (micState != MicPermissionState.GRANTED || !voiceService.isSpeechRecognitionAvailable()) {
                    wakeTurnInFlight.set(false)
                    voiceService.resumeWakeWordAfterTurn()
                    _uiEvents.tryEmit("Microphone ready nahi hai for voice command.")
                    return@speakWakeAcknowledgement
                }
                voiceManager.startCommandListening(
                    language = currentSettings.voiceLanguage,
                    onTranscript = { commandTranscript ->
                        _inputText.value = ""
                        wakeWordManager.reportMicState(WakeMicState.PROCESSING)
                        conversationService.sendMessage(
                            rawText = commandTranscript,
                            forceSpeakResponse = true,
                            onVoiceTurnComplete = {
                                wakeTurnInFlight.set(false)
                                voiceService.resumeWakeWordAfterTurn()
                            }
                        )
                    },
                    onError = { errMsg ->
                        wakeTurnInFlight.set(false)
                        voiceService.resumeWakeWordAfterTurn()
                        _uiEvents.tryEmit(errMsg)
                    }
                )
            }
        )
    }

    fun setPendingAttachment(uri: String?) {
        _pendingAttachmentUri.value = uri?.takeIf { it.isNotBlank() }
    }

    fun clearPendingAttachment() {
        _pendingAttachmentUri.value = null
    }

    fun onInputTextChange(text: String) {
        _inputText.value = text
    }

    fun applySuggestion(suggestion: SmartSuggestion) {
        if (suggestion.id == "routine" || suggestion.id == "study_plan" || suggestion.id == "quiz_me" || suggestion.id == "flashcards") {
            conversationService.sendMessage(suggestion.promptTemplate)
        } else {
            val current = _inputText.value.trim()
            if (current.isEmpty()) {
                _inputText.value = suggestion.promptTemplate
            } else {
                conversationService.sendMessage("${suggestion.promptTemplate}$current")
                _inputText.value = ""
            }
        }
    }

    fun sendCurrentMessage() {
        val text = _inputText.value.trim()
        val attachUri = _pendingAttachmentUri.value
        if (text.isEmpty() && attachUri.isNullOrBlank()) return
        _inputText.value = ""
        _pendingAttachmentUri.value = null
        conversationService.sendMessage(
            rawText = text,
            forceSpeakResponse = _voiceModeActive.value,
            attachmentUri = attachUri,
            attachmentLabel = if (!attachUri.isNullOrBlank()) "Photo attachment" else null
        )
    }

    fun sendQuickPrompt(prompt: String) {
        val clean = prompt.trim()
        if (clean.isEmpty()) return
        conversationService.sendMessage(
            rawText = clean,
            forceSpeakResponse = _voiceModeActive.value
        )
    }

    fun acceptMemoryConsent() {
        viewModelScope.launch {
            when (val res = conversationService.acceptMemoryConsent()) {
                is MemorySaveResult.Saved -> {
                    _uiEvents.tryEmit(
                        if (res.replacedPrevious) "Preference memory update ho gayi."
                        else "Memory me save kar liya."
                    )
                }
                MemorySaveResult.Paused -> _uiEvents.tryEmit("Memory abhi paused hai.")
                MemorySaveResult.SensitiveBlocked -> _uiEvents.tryEmit("Sensitive details save nahi kiye ja sakte.")
                is MemorySaveResult.Failed -> _uiEvents.tryEmit(res.message)
                else -> Unit
            }
        }
    }

    fun dismissMemoryConsent() {
        conversationService.dismissMemoryConsent()
    }

    fun acceptProactiveSuggestion(suggestion: ProactiveSuggestion) {
        conversationService.clearProactiveSuggestion()
        when (suggestion.actionType) {
            ProactiveActionType.OPEN_STUDY_MODE -> _routeRequests.tryEmit("study_mode")
            ProactiveActionType.OPEN_ROUTINE_BUILDER -> _routeRequests.tryEmit("routines")
            ProactiveActionType.CREATE_STUDY_ROUTINE -> {
                viewModelScope.launch {
                    val parts = suggestion.payload.split("|")
                    val name = parts.getOrNull(0)?.takeIf { it.isNotBlank() && parts.size > 1 }
                        ?: "Exam Prep Study Routine"
                    val time = parts.getOrNull(1) ?: "06:00 PM"
                    val repeat = parts.getOrNull(2) ?: "Daily"
                    routineService.createRoutine(
                        name = name,
                        triggerType = RoutineTriggerType.DAILY,
                        timeLabel = time,
                        repeatDays = repeat,
                        actionType = RoutineActionType.START_STUDY_MODE,
                        actionPayload = suggestion.payload
                    )
                    _uiEvents.tryEmit("$name ($time) routines me add kar diya!")
                    _routeRequests.tryEmit("routines")
                }
            }
            ProactiveActionType.CREATE_REMINDER -> {
                viewModelScope.launch {
                    reminderService.createFromNaturalCommand(suggestion.payload)
                    _uiEvents.tryEmit("Reminder added.")
                }
            }
        }
    }

    fun dismissProactiveSuggestion(id: String) {
        conversationService.dismissProactiveSuggestion(id)
    }

    fun prefillImageGenerationPrompt() {
        val current = _inputText.value.trim()
        if (current.isEmpty()) {
            _inputText.value = "Generate an image of "
        } else {
            _inputText.value = ""
            conversationService.sendMessage(
                rawText = "Generate an image of $current",
                forceSpeakResponse = _voiceModeActive.value
            )
        }
    }

    // Voice controls
    fun interruptAndListen() {
        val s = settings.value
        if (!s.voiceEnabled) {
            if (isStreaming.value || isSpeaking.value) {
                conversationService.interruptForUserSpeech()
                voiceService.cancelListening()
            }
            _uiEvents.tryEmit("Voice disabled hai. Settings → Voice & Speech me enable karo.")
            return
        }
        val micState = voiceService.refreshMicPermission()
        if (micState == MicPermissionState.DENIED || micState != MicPermissionState.GRANTED) {
            if (isStreaming.value || isSpeaking.value) {
                conversationService.stopGeneration()
                voiceService.stopSpeaking()
            }
            _uiEvents.tryEmit("Microphone permission allow karo to Mikasa voice input use kar sake.")
            return
        }

        if (voiceService.geminiLiveService.isActive()) {
            voiceService.interruptCurrentTurn()
            return
        }

        conversationService.interruptForUserSpeech()
        if (s.geminiLiveEnabled && s.hasApiKey) {
            startGeminiLiveVoice()
        } else {
            startOnDeviceVoiceInput()
        }
    }

    fun startInAppVoiceInput() {
        val s = settings.value
        if (!s.voiceEnabled) {
            _uiEvents.tryEmit("Voice disabled hai. Settings → Voice & Speech me enable karo.")
            return
        }
        val micState = voiceService.refreshMicPermission()
        if (micState == MicPermissionState.DENIED) {
            _uiEvents.tryEmit("Microphone permission allow karo to Mikasa voice input use kar sake.")
            return
        }

        if (s.geminiLiveEnabled && s.hasApiKey) {
            startGeminiLiveVoice()
            return
        }

        startOnDeviceVoiceInput()
    }

    private fun startOnDeviceVoiceInput() {
        val s = settings.value
        if (!voiceService.isSpeechRecognitionAvailable()) {
            val msg = "Voice input is not supported on this device."
            voiceService.setErrorState(msg)
            _uiEvents.tryEmit(msg)
            return
        }

        if (isStreaming.value ||
            isSpeaking.value ||
            voiceRuntimeState.value.sessionState == VoiceSessionState.THINKING ||
            voiceRuntimeState.value.sessionState == VoiceSessionState.PAUSED
        ) {
            conversationService.interruptForUserSpeech()
        } else {
            voiceService.stopSpeaking()
        }

        voiceService.startListening(
            language = s.voiceLanguage,
            onTranscript = { transcript ->
                _inputText.value = ""
                val shouldLoopHandsFree = _voiceModeActive.value && settings.value.handsFreeMode
                conversationService.sendMessage(
                    rawText = transcript,
                    forceSpeakResponse = _voiceModeActive.value || settings.value.autoSpeak,
                    onVoiceTurnComplete = {
                        if (shouldLoopHandsFree && _voiceModeActive.value && settings.value.handsFreeMode) {
                            viewModelScope.launch {
                                delay(350)
                                if (_voiceModeActive.value && settings.value.handsFreeMode && !isStreaming.value) {
                                    startOnDeviceVoiceInput()
                                }
                            }
                        }
                    }
                )
            },
            onError = { errorMsg ->
                _uiEvents.tryEmit(errorMsg)
            }
        )
    }

    fun startGeminiLiveVoice() {
        val s = settings.value
        if (!s.voiceEnabled) {
            _uiEvents.tryEmit("Voice disabled hai. Settings → Voice & Speech me enable karo.")
            return
        }
        val micState = voiceService.refreshMicPermission()
        if (micState != MicPermissionState.GRANTED) {
            _uiEvents.tryEmit("Microphone permission allow karo for Gemini Live.")
            return
        }
        viewModelScope.launch {
            val apiKey = settingsService.resolveActiveApiKey().key.trim()
            if (apiKey.isBlank()) {
                _uiEvents.tryEmit("Gemini API key needed for Live; using on-device voice.")
                startOnDeviceVoiceInput()
                return@launch
            }
            val memoryContext = memoryService.buildPromptContextForTurn(
                userMessage = "Voice conversation",
                intent = com.example.types.CommandIntent.GENERAL_CHAT,
                memoryEnabled = s.memoryEnabled
            )
            val systemInstruction = com.example.utils.Constants.buildSystemInstruction(
                assistantName = s.assistantName,
                preferredUserName = s.preferredUserName,
                responseStyle = s.responseStyle,
                memoryContext = memoryContext,
                shortTermContext = contextManager.buildPromptContext(),
                languageHint = s.voiceLanguage.label
            )
            voiceService.startGeminiLive(
                apiKey = apiKey,
                voiceProfile = s.selectedVoiceProfile,
                systemInstruction = systemInstruction,
                onTranscriptPair = { u, a ->
                    conversationService.appendVoiceTranscriptPair(u, a)
                    viewModelScope.launch {
                        when (val cmdRes = voiceCommandRouter.executeIfActionableSmartphoneCommand(u)) {
                            is CommandExecutionResult.ExecutedNatively -> {
                                _uiEvents.tryEmit(cmdRes.message)
                                cmdRes.navigationRoute?.let { _routeRequests.tryEmit(it) }
                                refreshSmartControlSnapshot(cmdRes.message)
                            }
                            is CommandExecutionResult.ConfirmationRequired -> {
                                _uiEvents.tryEmit(cmdRes.promptMessage)
                            }
                            is CommandExecutionResult.PermissionRequired -> {
                                _uiEvents.tryEmit(cmdRes.message)
                                openPermissionSettingsByName(cmdRes.permissionDomainName)
                            }
                            is CommandExecutionResult.UnsupportedInPhase1 -> {
                                _uiEvents.tryEmit(cmdRes.message)
                            }
                            else -> Unit
                        }
                    }
                },
                onFallbackRequired = { reason ->
                    _uiEvents.tryEmit(reason)
                    if (_voiceModeActive.value) {
                        startOnDeviceVoiceInput()
                    }
                }
            )
        }
    }

    fun stopGeminiLiveVoice() {
        voiceService.stopGeminiLive()
    }

    fun stopVoiceListening() {
        if (voiceService.geminiLiveService.isActive()) {
            voiceService.stopGeminiLive()
        }
        voiceService.stopListening()
    }

    fun openVoiceMode(startListening: Boolean = false) {
        val currentSettings = settings.value
        if (!currentSettings.voiceEnabled) {
            _uiEvents.tryEmit("Voice disabled hai. Settings → Voice & Speech me enable karo.")
            return
        }
        _voiceModeActive.value = true
        voiceService.refreshMicPermission()
        if (startListening) {
            startInAppVoiceInput()
        }
    }

    fun toggleVoiceMode() {
        val currentSettings = settings.value
        if (!currentSettings.voiceEnabled) {
            _uiEvents.tryEmit("Voice disabled hai. Settings → Voice & Speech me enable karo.")
            return
        }
        val next = !_voiceModeActive.value
        _voiceModeActive.value = next
        if (!next) {
            voiceService.stopGeminiLive()
            voiceService.cancelListening()
            voiceService.stopSpeaking()
        } else {
            voiceService.refreshMicPermission()
        }
    }

    fun closeVoiceMode() {
        _voiceModeActive.value = false
        voiceService.stopGeminiLive()
        voiceService.cancelListening()
        voiceService.stopSpeaking()
    }

    fun speakMessage(text: String) {
        val s = settings.value
        if (!s.voiceEnabled) {
            _uiEvents.tryEmit("Voice disabled hai. Settings → Voice me enable karo.")
            return
        }
        voiceService.speak(text = text, voiceSettings = s.toVoiceSettings())
    }

    fun stopSpeaking() = voiceService.stopSpeaking()
    fun pauseSpeaking() = voiceService.pauseSpeaking()
    fun resumeSpeaking() = voiceService.resumeSpeaking()
    fun repeatLastResponse() = conversationService.repeatLastAssistantMessage()
    fun stopGeneration() = conversationService.stopGeneration()
    fun regenerateLastResponse() = conversationService.regenerateLastResponse()

    fun clearConversation() {
        conversationService.clearConversation()
        _uiEvents.tryEmit("Conversation clear ho gaya.")
    }

    // Settings Actions
    fun saveGeminiApiKey(rawKey: String) {
        val validation = GeminiKeyManager.validateKeyFormat(rawKey)
        if (!validation.isValid) {
            _uiEvents.tryEmit(validation.reason ?: "Please enter a valid Gemini API key.")
            return
        }
        viewModelScope.launch {
            settingsService.saveGeminiApiKey(validation.sanitizedKey)
            val diag = geminiConnectionService.testConnection()
            _uiEvents.tryEmit(diag.statusMessage.ifBlank { "Gemini API key saved." })
        }
    }

    fun clearGeminiApiKey() {
        viewModelScope.launch {
            settingsService.clearGeminiApiKey()
            geminiConnectionService.refreshKeyPresenceOnly()
            _uiEvents.tryEmit("Gemini API key removed.")
        }
    }

    fun testGeminiConnection() {
        viewModelScope.launch {
            val diag = geminiConnectionService.testConnection()
            if (diag.statusMessage.isNotBlank()) {
                _uiEvents.tryEmit(diag.statusMessage)
            }
        }
    }

    fun updateModel(modelId: String) {
        viewModelScope.launch {
            settingsService.updateModel(modelId)
            geminiConnectionService.onModelSelected(modelId)
            if (settings.value.hasApiKey) {
                val diag = geminiConnectionService.testConnection()
                if (diag.statusMessage.isNotBlank()) {
                    _uiEvents.tryEmit(diag.statusMessage)
                }
            }
        }
    }

    fun updateTemperature(temperature: Float) {
        viewModelScope.launch { settingsService.updateTemperature(temperature) }
    }

    fun updateVoiceEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsService.updateVoiceEnabled(enabled)
            if (!enabled) {
                voiceService.cancelListening()
                voiceService.stopSpeaking()
                _voiceModeActive.value = false
            }
        }
    }

    fun updateVoiceProvider(provider: VoiceProviderType) {
        viewModelScope.launch {
            settingsService.updateVoiceProvider(provider)
            if (provider == VoiceProviderType.SYSTEM) {
                voiceService.clearFallbackNotice()
                voiceService.clearErrorState()
            }
            _uiEvents.tryEmit(
                if (provider == VoiceProviderType.ELEVENLABS) {
                    "Optional ElevenLabs selected (System Voice stays active if unavailable)."
                } else {
                    "System Voice (Android On-Device TTS) set as active voice."
                }
            )
        }
    }

    fun saveElevenLabsApiKey(rawKey: String) {
        val clean = Helpers.sanitizeKeyForMasking(rawKey)
        if (clean.length < 10) {
            _uiEvents.tryEmit("Please enter a valid ElevenLabs API key.")
            return
        }
        viewModelScope.launch {
            settingsService.saveElevenLabsApiKey(clean)
            val diag = voiceService.testElevenLabsConnection(clean)
            _uiEvents.tryEmit(diag.statusMessage.ifBlank { "ElevenLabs API key saved." })
        }
    }

    fun clearElevenLabsApiKey() {
        viewModelScope.launch {
            settingsService.clearElevenLabsApiKey()
            if (settings.value.voiceProvider == VoiceProviderType.ELEVENLABS) {
                settingsService.updateVoiceProvider(VoiceProviderType.SYSTEM)
            }
            voiceService.refreshElevenLabsKeyPresence(false)
            _uiEvents.tryEmit("ElevenLabs API key removed. Using System Voice.")
        }
    }

    fun testElevenLabsConnection() {
        viewModelScope.launch {
            val key = settingsService.getDecryptedElevenLabsApiKey()
            val diag = voiceService.testElevenLabsConnection(key)
            if (diag.statusMessage.isNotBlank()) {
                _uiEvents.tryEmit(diag.statusMessage)
            }
        }
    }

    fun refreshElevenLabsVoices() {
        viewModelScope.launch {
            val key = settingsService.getDecryptedElevenLabsApiKey()
            if (key.isBlank()) {
                _uiEvents.tryEmit("Save your ElevenLabs API key first to load voices.")
                return@launch
            }
            val diag = voiceService.fetchElevenLabsVoices(key)
            if (diag.status == ElevenLabsConnectionStatus.CONNECTED) {
                _uiEvents.tryEmit("Loaded ${diag.availableVoices.size} ElevenLabs voice(s).")
            } else if (diag.statusMessage.isNotBlank()) {
                _uiEvents.tryEmit(diag.statusMessage)
            }
        }
    }

    fun saveElevenLabsVoiceId(voiceId: String, voiceName: String = "") {
        val trimmed = voiceId.trim()
        if (trimmed.isBlank()) {
            _uiEvents.tryEmit("Please enter a valid ElevenLabs Voice ID.")
            return
        }
        viewModelScope.launch {
            val resolvedName = voiceName.ifBlank {
                elevenLabsDiagnostics.value.availableVoices
                    .firstOrNull { it.voiceId == trimmed }
                    ?.name
                    .orEmpty()
            }
            settingsService.updateElevenLabsVoiceId(trimmed, resolvedName)
            _uiEvents.tryEmit(
                if (resolvedName.isNotBlank()) "Active ElevenLabs voice set to $resolvedName."
                else "ElevenLabs Voice ID saved."
            )
        }
    }

    fun previewElevenLabsVoice(voiceId: String, voiceName: String = "") {
        val targetId = voiceId.trim().ifBlank { settings.value.elevenLabsVoiceId }
        if (targetId.isBlank()) {
            _uiEvents.tryEmit("Enter or select an ElevenLabs Voice ID to preview.")
            return
        }
        viewModelScope.launch {
            val key = settingsService.getDecryptedElevenLabsApiKey()
            voiceService.previewElevenLabsVoice(
                voiceId = targetId,
                voiceSettings = settings.value.toVoiceSettings(),
                apiKeyOverride = key
            )
        }
    }

    fun updateElevenLabsStability(value: Float) {
        viewModelScope.launch { settingsService.updateElevenLabsStability(value) }
    }

    fun updateElevenLabsSimilarity(value: Float) {
        viewModelScope.launch { settingsService.updateElevenLabsSimilarity(value) }
    }

    fun updateElevenLabsStyle(value: Float) {
        viewModelScope.launch { settingsService.updateElevenLabsStyle(value) }
    }

    fun runTestMikasaVoice(sentence: String) {
        val s = settings.value
        if (!s.voiceEnabled) {
            _uiEvents.tryEmit("Voice disabled hai. Enable Voice first.")
            return
        }
        voiceService.runTestMikasaVoice(sentence, s.toVoiceSettings())
    }

    fun updateVoiceLanguage(language: VoiceLanguage) {
        viewModelScope.launch { settingsService.updateVoiceLanguage(language) }
    }

    fun updatePreferredLanguageTag(localeTag: String) {
        viewModelScope.launch { settingsService.updatePreferredLanguageTag(localeTag) }
    }

    fun updateSpeechNormalizerEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsService.updateSpeechNormalizerEnabled(enabled) }
    }

    fun updateWakeWordEnabled(enabled: Boolean) {
        viewModelScope.launch {
            if (enabled) {
                val micState = voiceService.refreshMicPermission()
                if (micState != MicPermissionState.GRANTED) {
                    settingsService.updateWakeWordEnabled(false)
                    voiceService.stopWakeWordListening()
                    _uiEvents.tryEmit("Microphone permission allow karo before enabling Wake Word.")
                    return@launch
                }
                settingsService.updateWakeWordEnabled(true)
                val started = voiceService.startWakeWordListening(settings.value.toVoiceSettings())
                _uiEvents.tryEmit(
                    if (started) "Wake word listening active for \"${settings.value.wakePhrase}\"."
                    else voiceService.requestWakeWordSetup()
                )
            } else {
                settingsService.updateWakeWordEnabled(false)
                voiceService.stopWakeWordListening()
                _uiEvents.tryEmit("Wake word stopped.")
            }
        }
    }

    fun updateWakeWordSensitivity(value: Float) {
        viewModelScope.launch {
            settingsService.updateWakeWordSensitivity(value)
            if (settings.value.wakeWordEnabled) {
                voiceService.applyVoiceSettings(settings.value.toVoiceSettings().copy(wakeWordSensitivity = value))
            }
        }
    }

    fun testWakeWord() {
        val msg = voiceService.testWakeWord()
        _uiEvents.tryEmit(msg)
    }

    fun openBatteryOptimizationSettings() {
        val intent = Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { getApplication<Application>().startActivity(intent) }.onFailure {
            openPermissionSettings(PermissionDomain.MICROPHONE)
        }
    }

    fun updatePhoneAppControlEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsService.updatePhoneAppControlEnabled(enabled) }
    }

    fun updateMediaControlEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsService.updateMediaControlEnabled(enabled) }
    }

    fun updateCommandConfirmationEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsService.updateCommandConfirmationEnabled(enabled) }
    }

    fun updateTtsEngine(enginePackage: String) {
        viewModelScope.launch {
            settingsService.updateSelectedTtsEngine(enginePackage)
            voiceService.ttsService.setEngine(enginePackage)
            _uiEvents.tryEmit(
                if (enginePackage.isBlank()) "Switched to System Default TTS engine."
                else "TTS engine updated (with automatic fallback if unavailable)."
            )
        }
    }

    fun selectVoiceProfile(profile: MikasaVoiceProfile) {
        viewModelScope.launch {
            settingsService.updateSelectedVoiceProfile(profile)
            settingsService.updateVoicePitch(profile.pitch)
            settingsService.updateSpeechSpeed(profile.rate)
            _uiEvents.tryEmit("Voice profile set to ${profile.title}.")
        }
    }

    fun selectVoicePersonalityId(id: String) {
        viewModelScope.launch {
            val personality = com.example.types.VoicePersonalityRegistry.getById(id)
            settingsService.updateVoicePersonalityId(personality.id)
            settingsService.updateVoicePitch(personality.pitch)
            settingsService.updateSpeechSpeed(personality.rate)
            _uiEvents.tryEmit("Voice Studio: ${personality.name} selected.")
        }
    }

    fun updateEmotionAwareVoice(enabled: Boolean) {
        viewModelScope.launch {
            settingsService.updateEmotionAwareVoice(enabled)
            _uiEvents.tryEmit(if (enabled) "Emotion-aware voice modulation enabled." else "Emotion-aware voice modulation disabled.")
        }
    }

    fun updateAutoVoiceSelection(enabled: Boolean) {
        viewModelScope.launch {
            settingsService.updateAutoVoiceSelection(enabled)
            _uiEvents.tryEmit(if (enabled) "Auto voice context selection enabled." else "Auto voice context selection disabled.")
        }
    }

    fun resetVoiceSettings() {
        viewModelScope.launch {
            settingsService.resetVoiceSettings()
            _uiEvents.tryEmit("Voice settings reset to defaults.")
        }
    }

    fun previewVoiceProfile(profile: MikasaVoiceProfile) {
        val s = settings.value
        if (!s.voiceEnabled) {
            _uiEvents.tryEmit("Voice disabled hai. Enable Voice first.")
            return
        }
        voiceService.previewVoiceProfile(profile, s.toVoiceSettings())
    }

    fun updateGeminiLiveEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsService.updateGeminiLiveEnabled(enabled)
            if (!enabled) {
                voiceService.stopGeminiLive()
            }
            _uiEvents.tryEmit(
                if (enabled) "Gemini Live bidirectional voice enabled (on-device fallback active)."
                else "Using on-device Voice & Speech."
            )
        }
    }

    fun updateSelectedVoiceId(voiceId: String) {
        viewModelScope.launch { settingsService.updateSelectedVoiceId(voiceId) }
    }

    fun updateSpeechSpeedPreset(preset: SpeechSpeedPreset) {
        viewModelScope.launch { settingsService.updateSpeechSpeed(preset.rate) }
    }

    fun updateSpeechSpeed(speed: Float) {
        viewModelScope.launch { settingsService.updateSpeechSpeed(speed) }
    }

    fun updateVoicePitch(pitch: Float) {
        viewModelScope.launch { settingsService.updateVoicePitch(pitch) }
    }

    fun updateVoiceVolume(volume: Float) {
        viewModelScope.launch { settingsService.updateVoiceVolume(volume) }
    }

    fun updateAutoSpeak(enabled: Boolean) {
        viewModelScope.launch { settingsService.updateAutoSpeak(enabled) }
    }

    fun updateHandsFreeMode(enabled: Boolean) {
        viewModelScope.launch {
            settingsService.updateHandsFreeMode(enabled)
            if (enabled) {
                _uiEvents.tryEmit("Hands-Free ON (active while Mikasa is open on screen).")
            }
        }
    }

    fun updateInterruptMikasaEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsService.updateInterruptMikasaEnabled(enabled)
            _uiEvents.tryEmit(
                if (enabled) "Barge-in ON — tap orb/mic or speak (on AEC devices) to interrupt Mikasa."
                else "Barge-in OFF — Mikasa will finish speaking unless you tap Stop."
            )
        }
    }

    fun updateWakePhrase(phrase: String) {
        viewModelScope.launch {
            settingsService.updateWakePhrase(phrase)
            _uiEvents.tryEmit("Wake phrase saved for native setup.")
        }
    }

    fun requestWakeWordSetup(): String {
        val info = voiceService.requestWakeWordSetup()
        _uiEvents.tryEmit(info)
        return info
    }

    fun testVoice() {
        val s = settings.value
        if (!s.voiceEnabled) {
            _uiEvents.tryEmit("Voice disabled hai. Enable Voice first.")
            return
        }
        voiceService.testVoice(s.toVoiceSettings())
    }

    fun previewVoice(voiceId: String) {
        val s = settings.value.copy(selectedVoiceId = voiceId)
        voiceService.testVoice(s.toVoiceSettings())
    }

    fun updateDarkMode(enabled: Boolean) {
        viewModelScope.launch { settingsService.updateDarkMode(enabled) }
    }

    fun updateAccentTheme(theme: AccentTheme) {
        viewModelScope.launch { settingsService.updateAccentTheme(theme) }
    }

    fun updateAnimationsEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsService.updateAnimationsEnabled(enabled) }
    }

    fun updateAssistantName(name: String) {
        viewModelScope.launch { settingsService.updateAssistantName(name) }
    }

    fun updatePreferredUserName(name: String) {
        viewModelScope.launch { settingsService.updatePreferredUserName(name) }
    }

    fun updateResponseStyle(style: ResponseStyle) {
        viewModelScope.launch { settingsService.updateResponseStyle(style) }
    }

    fun updateMemoryEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsService.updateMemoryEnabled(enabled)
            _uiEvents.tryEmit(
                if (enabled) "Memory ON — non-sensitive context save ho sakta hai."
                else "Memory paused — existing memories safe hain."
            )
        }
    }

    // Smart Memory CRUD
    fun addMemoryItem(type: MemoryType, content: String) {
        viewModelScope.launch {
            when (
                val res = memoryService.addMemoryDetailed(
                    type = type,
                    content = content,
                    isPinned = true,
                    respectPausedState = true,
                    memoryEnabled = settings.value.memoryEnabled
                )
            ) {
                is MemorySaveResult.Saved -> _uiEvents.tryEmit(
                    if (res.replacedPrevious) "Preference memory updated." else "Memory me save ho gaya."
                )
                MemorySaveResult.Duplicate -> _uiEvents.tryEmit("Ye memory pehle se saved hai.")
                MemorySaveResult.Paused -> _uiEvents.tryEmit("Memory paused hai. ON karke save karein.")
                MemorySaveResult.SensitiveBlocked -> _uiEvents.tryEmit("Sensitive details (OTP, password, API key) save nahi kiye ja sakte.")
                is MemorySaveResult.Failed -> _uiEvents.tryEmit(res.message)
            }
        }
    }

    fun updateMemoryItem(id: String, type: MemoryType, newContent: String) {
        viewModelScope.launch {
            val ok = memoryService.updateMemory(id, type, newContent)
            _uiEvents.tryEmit(if (ok) "Memory update ho gayi." else "Sensitive info allowed nahi hai ya save fail hua.")
        }
    }

    fun removeMemoryItem(id: String) {
        viewModelScope.launch { memoryService.removeMemory(id) }
    }

    fun clearAllMemories() {
        viewModelScope.launch {
            memoryService.clearMemories()
            _uiEvents.tryEmit("All memories cleared.")
        }
    }

    fun exportMemoriesToClipboard() {
        val text = memoryService.exportMemories()
        Helpers.copyToClipboard(getApplication(), "Mikasa AI Memories", text)
        _uiEvents.tryEmit("Memories clipboard me export ho gayi.")
    }

    // Routines CRUD & Run
    fun createRoutine(
        name: String,
        triggerType: RoutineTriggerType,
        timeLabel: String,
        repeatDays: String,
        actionType: RoutineActionType,
        actionPayload: String
    ) {
        viewModelScope.launch {
            routineService.createRoutine(name, triggerType, timeLabel, repeatDays, actionType, actionPayload)
            _uiEvents.tryEmit("Routine '$name' saved.")
        }
    }

    fun toggleRoutine(id: String) {
        viewModelScope.launch { routineService.toggleRoutine(id) }
    }

    fun deleteRoutine(id: String) {
        viewModelScope.launch { routineService.deleteRoutine(id) }
    }

    fun runRoutine(routine: RoutineItem) {
        when (val outcome = routineService.executeRoutine(routine)) {
            is RoutineRunOutcome.OpenStudyMode -> {
                studyModeService.startSession(routine.name, outcome.topic, 45, focusMode = true)
                _uiEvents.tryEmit(outcome.message)
                _routeRequests.tryEmit("study_mode")
            }
            is RoutineRunOutcome.OpenCodingMode -> {
                _uiEvents.tryEmit(outcome.message)
                _routeRequests.tryEmit("coding_mode")
            }
            is RoutineRunOutcome.SpeakOrNotify -> {
                _uiEvents.tryEmit(outcome.message)
                if (outcome.speakText != null && settings.value.voiceEnabled) {
                    voiceService.speak(outcome.speakText, settings.value.toVoiceSettings())
                }
            }
            is RoutineRunOutcome.AndroidAppVersionOnly -> {
                _uiEvents.tryEmit(outcome.message)
            }
        }
    }

    // Reminders CRUD
    fun createReminder(title: String, notes: String, scheduledTimeLabel: String, repeatLabel: String) {
        viewModelScope.launch {
            val item = reminderService.createReminder(title, notes, scheduledTimeLabel, repeatLabel = repeatLabel)
            val status = reminderService.tryPostReminderNotification(item)
            _uiEvents.tryEmit(status.note)
        }
    }

    fun toggleReminderCompleted(id: String) {
        viewModelScope.launch { reminderService.toggleCompleted(id) }
    }

    fun deleteReminder(id: String) {
        viewModelScope.launch { reminderService.deleteReminder(id) }
    }

    // Custom Commands CRUD
    fun addCustomCommand(
        triggerPhrase: String,
        description: String,
        actionType: CustomCommandActionType,
        actionPayload: String,
        studyDurationMinutes: Int
    ) {
        viewModelScope.launch {
            customCommandService.addCommand(triggerPhrase, description, actionType, actionPayload, studyDurationMinutes)
            _uiEvents.tryEmit("Custom command \"$triggerPhrase\" saved.")
        }
    }

    fun deleteCustomCommand(id: String) {
        viewModelScope.launch { customCommandService.deleteCommand(id) }
    }

    fun runCustomCommandPhrase(phrase: String) {
        conversationService.sendMessage(phrase, forceSpeakResponse = _voiceModeActive.value)
    }

    // Study Mode actions
    fun setStudyDifficulty(level: StudyDifficulty) = studyModeService.setDifficulty(level)

    fun startStudySession(subject: String, topic: String, durationMinutes: Int, focusMode: Boolean) {
        studyModeService.startSession(subject, topic, durationMinutes, focusMode = focusMode)
        _uiEvents.tryEmit("Study session started: $subject — $topic")
    }

    fun toggleStudyGoal(goal: String) = studyModeService.toggleGoal(goal)
    fun toggleStudyFocusMode() = studyModeService.toggleFocusMode()
    fun updateStudyNotes(notes: String) = studyModeService.updateSessionNotes(notes)

    fun endStudySession() {
        studyModeService.endSession()
        _uiEvents.tryEmit("Study session summary ready!")
    }

    fun runStudyToolPrompt(tool: StudyToolType, subject: String, topic: String) {
        val prompt = studyModeService.buildStudyPrompt(tool, subject, topic)
        conversationService.sendMessage(prompt)
    }

    // Coding Mode actions
    fun setCodingLanguage(language: CodingLanguage) = codingModeService.setLanguage(language)
    fun setCodingAction(action: CodingActionType) = codingModeService.setAction(action)

    fun runCodingPrompt(codeOrQuestion: String, targetConvert: CodingLanguage? = null) {
        if (codeOrQuestion.isBlank()) return
        val prompt = codingModeService.buildCodingPrompt(
            codeOrQuestion = codeOrQuestion,
            targetConversionLanguage = targetConvert
        )
        conversationService.sendMessage(prompt)
    }

    // Confirmations & Permissions
    fun confirmPendingAction() {
        val parsed = actionConfirmationService.consumePending() ?: return
        conversationService.executeConfirmedCommand(
            parsedCommand = parsed,
            forceSpeakResponse = _voiceModeActive.value
        )
    }

    fun cancelPendingAction() {
        val parsed = actionConfirmationService.pendingConfirmation.value?.parsedCommand
        actionConfirmationService.cancelPending()
        if (parsed != null) {
            conversationService.notifyActionCancelled(parsed)
        }
    }

    fun openPermissionSettings(domain: PermissionDomain) {
        val opened = androidPermissionManager.openPermissionSettings(domain)
        if (!opened) {
            _uiEvents.tryEmit("System settings open nahi ho paayi.")
        }
    }

    fun openPermissionSettingsForItem(item: DetailedPermissionItem) {
        val opened = permissionManager.openSettingsForItem(item)
        if (!opened) {
            _uiEvents.tryEmit("System settings open nahi ho paayi.")
        }
    }

    fun openPermissionSettingsByName(domainName: String) {
        val domain = runCatching { PermissionDomain.valueOf(domainName) }.getOrNull()
        if (domain != null) openPermissionSettings(domain)
    }

    fun refreshSmartControlSnapshot(feedback: String = _smartControlSnapshot.value.lastControlFeedback) {
        runCatching {
            _smartControlSnapshot.value = smartphoneControlManager.captureSnapshot(lastFeedback = feedback)
        }
    }

    fun launchAppFromControl(app: InstalledAppInfo) {
        if (!settings.value.phoneAppControlEnabled) {
            val msg = "Phone & App Control is currently disabled in Settings."
            _uiEvents.tryEmit(msg)
            refreshSmartControlSnapshot(msg)
            return
        }
        val msg = when (val outcome = smartphoneControlManager.openApp(app.packageName)) {
            is AppLaunchOutcome.Launched -> "Opening ${outcome.appName}."
            is AppLaunchOutcome.MultipleMatches -> "Multiple matching apps found for ${outcome.requestedName}."
            is AppLaunchOutcome.NotFound -> "${outcome.requestedName} is not installed."
            is AppLaunchOutcome.Failed -> outcome.reason
        }
        _uiEvents.tryEmit(msg)
        refreshSmartControlSnapshot(msg)
    }

    fun openSystemSettingsFromControl() {
        val ok = smartphoneControlManager.openSystemSettings()
        val msg = if (ok) "Opening Android Settings." else "Unable to open Android Settings."
        _uiEvents.tryEmit(msg)
        refreshSmartControlSnapshot(msg)
    }

    fun toggleFlashlightControl(enable: Boolean) {
        val msg = when (val outcome = smartphoneControlManager.toggleFlashlight(enable)) {
            is FlashlightOutcome.Toggled -> outcome.summary
            is FlashlightOutcome.Unsupported -> outcome.reason
            is FlashlightOutcome.Failed -> outcome.reason
        }
        _uiEvents.tryEmit(msg)
        refreshSmartControlSnapshot(msg)
    }

    fun adjustBrightnessControl(increase: Boolean) {
        val msg = when (val outcome = smartphoneControlManager.adjustBrightness(increase)) {
            is BrightnessOutcome.Updated -> outcome.summary
            is BrightnessOutcome.PermissionRequired -> {
                openPermissionSettings(PermissionDomain.WRITE_SETTINGS)
                outcome.reason
            }
            is BrightnessOutcome.Failed -> outcome.reason
        }
        _uiEvents.tryEmit(msg)
        refreshSmartControlSnapshot(msg)
    }

    fun setBrightnessPercentControl(percent: Int) {
        val msg = when (val outcome = smartphoneControlManager.setBrightnessPercent(percent)) {
            is BrightnessOutcome.Updated -> outcome.summary
            is BrightnessOutcome.PermissionRequired -> {
                openPermissionSettings(PermissionDomain.WRITE_SETTINGS)
                outcome.reason
            }
            is BrightnessOutcome.Failed -> outcome.reason
        }
        _uiEvents.tryEmit(msg)
        refreshSmartControlSnapshot(msg)
    }

    fun setVolumePercentControl(target: AudioStreamTarget, percent: Int) {
        val msg = when (val outcome = smartphoneControlManager.setVolumePercent(target, percent)) {
            is MediaControlOutcome.Executed -> outcome.message
            is MediaControlOutcome.Failed -> outcome.reason
        }
        _uiEvents.tryEmit(msg)
        refreshSmartControlSnapshot(msg)
    }

    fun muteVolumeControl(target: AudioStreamTarget, mute: Boolean) {
        val outcome = if (mute) {
            smartphoneControlManager.muteVolume(target)
        } else {
            smartphoneControlManager.unmuteVolume(target)
        }
        val msg = when (outcome) {
            is MediaControlOutcome.Executed -> outcome.message
            is MediaControlOutcome.Failed -> outcome.reason
        }
        _uiEvents.tryEmit(msg)
        refreshSmartControlSnapshot(msg)
    }

    fun openQuickSettingsControl(target: QuickSettingTarget) {
        val msg = when (val outcome = smartphoneControlManager.openQuickSettings(target)) {
            is QuickSettingsOutcome.Executed -> outcome.message
            is QuickSettingsOutcome.AccessibilityRequired -> {
                openPermissionSettings(PermissionDomain.ACCESSIBILITY)
                outcome.message
            }
            is QuickSettingsOutcome.RestrictedWithPanel -> outcome.message
        }
        _uiEvents.tryEmit(msg)
        refreshSmartControlSnapshot(msg)
    }

    fun runSmartControlCommand(commandText: String) {
        viewModelScope.launch {
            val feedback = when (val res = voiceCommandRouter.routeVoiceCommand(commandText)) {
                is CommandExecutionResult.ExecutedNatively -> {
                    res.navigationRoute?.let { _routeRequests.tryEmit(it) }
                    res.message
                }
                is CommandExecutionResult.ConfirmationRequired -> res.promptMessage
                is CommandExecutionResult.PermissionRequired -> {
                    openPermissionSettingsByName(res.permissionDomainName)
                    res.message
                }
                is CommandExecutionResult.UnsupportedInPhase1 -> res.message
                is CommandExecutionResult.HandledByAI -> "Opening chat for \"$commandText\"."
            }
            _uiEvents.tryEmit(feedback)
            refreshSmartControlSnapshot(feedback)
        }
    }

    fun refreshPermissions(micDeniedByUser: Boolean = false) {
        _permissions.value = permissionService.getPermissionsOverview()
        _detailedPermissions.value = androidPermissionManager.getAllPermissionsOverview()
        _phonePermissionsDashboard.value = permissionManager.getPhonePermissionsDashboard()
        _isAccessibilityEnabled.value = androidPermissionManager.isAccessibilityServiceEnabled()
        _isNotificationAccessEnabled.value = androidPermissionManager.isNotificationAccessEnabled()
        _installedAppsCount.value = appLauncherService.getInstalledLaunchableApps().size
        _canWriteSettings.value = brightnessService.canWriteSettings()
        _hasFlashlightHardware.value = flashlightService.hasFlashHardware()
        cameraVisionService.refreshCapabilityState()
        voiceService.refreshMicPermission(micDeniedByUser)
        refreshSmartControlSnapshot()
    }

    // Camera Vision Actions
    fun getCameraVisionService(): CameraVisionService = cameraVisionService

    fun refreshCameraCapability() {
        cameraVisionService.refreshCapabilityState()
    }

    fun toggleCameraVision(active: Boolean) {
        cameraVisionService.setCameraActive(active)
        conversationService.refreshSmartSuggestionsNow()
    }

    fun flipCameraLens() {
        cameraVisionService.toggleLensFacing()
    }

    fun toggleCameraLiveObserve(enabled: Boolean) {
        cameraVisionService.setLiveObserveEnabled(enabled)
    }

    fun captureAndAskCamera(imageCapture: ImageCapture?, question: String) {
        val state = cameraVisionState.value
        if (!state.isHardwareAvailable) {
            val err = MikasaError(
                category = MikasaErrorCategory.CAMERA_ERROR,
                userMessage = "Is device par camera hardware available nahi hai."
            )
            cameraVisionService.recordAnalysisFailure(err)
            triggerAvatarError()
            _uiEvents.tryEmit(err.userMessage)
            return
        }
        if (!state.hasCameraPermission) {
            val err = MikasaError(
                category = MikasaErrorCategory.PERMISSION_ERROR,
                userMessage = "Camera permission allow karo tabhi frame analyze hoga."
            )
            cameraVisionService.recordAnalysisFailure(err)
            triggerAvatarError()
            _uiEvents.tryEmit(err.userMessage)
            return
        }
        if (imageCapture == null) {
            _uiEvents.tryEmit("Camera preview abhi ready ho raha hai, ek second baad try karo.")
            return
        }
        if (!cameraVisionService.throttler.tryBeginAnalysis(ignoreThrottle = true)) {
            _uiEvents.tryEmit("Abhi ek frame analyze ho raha hai, ek moment ruko.")
            return
        }

        val cleanQuestion = question.trim().ifBlank {
            "Is photo me kya dikh raha hai? Clear Hinglish me batao."
        }
        cameraVisionService.markAnalyzing(cleanQuestion)
        cameraVisionService.captureSingleFrame(
            imageCapture = imageCapture,
            onCaptured = { bytes, rotation ->
                processCapturedFrameInternal(bytes, rotation, cleanQuestion, speakIfAuto = true)
            },
            onError = { err ->
                cameraVisionService.recordAnalysisFailure(err)
                triggerAvatarError()
                _uiEvents.tryEmit(err.userMessage)
            }
        )
    }

    fun analyzeAutoCameraFrame(bytes: ByteArray, rotationDegrees: Int, question: String) {
        val state = cameraVisionState.value
        if (!state.isCameraActive || !state.liveObserveEnabled) return
        if (!cameraVisionService.throttler.tryBeginAnalysis(ignoreThrottle = false)) return

        val cleanQuestion = question.trim().ifBlank {
            "Is live camera frame me main cheez kya dikh rahi hai? 1-2 short sentences me batao."
        }
        cameraVisionService.markAnalyzing(cleanQuestion)
        processCapturedFrameInternal(bytes, rotationDegrees, cleanQuestion, speakIfAuto = false)
    }

    private fun processCapturedFrameInternal(
        bytes: ByteArray,
        rotationDegrees: Int,
        question: String,
        speakIfAuto: Boolean
    ) {
        viewModelScope.launch {
            try {
                when (val prep = cameraVisionService.preprocessCapturedFrame(bytes, rotationDegrees)) {
                    is ImagePreprocessResult.Failure -> {
                        cameraVisionService.recordAnalysisFailure(prep.error)
                        triggerAvatarError()
                        _uiEvents.tryEmit(prep.error.userMessage)
                    }
                    is ImagePreprocessResult.Success -> {
                        val img = prep.image
                        val res = conversationService.analyzeCameraFrame(
                            question = question,
                            image = img.toInlineImagePart()
                        )
                        res.onSuccess { reply ->
                            cameraVisionService.recordAnalysisSuccess(
                                response = reply,
                                dimensions = "${img.width}x${img.height}"
                            )
                            triggerAvatarSuccess()
                            if (speakIfAuto && settings.value.voiceEnabled && settings.value.autoSpeak) {
                                voiceService.speak(reply, settings.value.toVoiceSettings())
                            }
                        }.onFailure { err ->
                            val mikasaErr = MikasaError.fromThrowable(
                                throwable = err,
                                fallbackCategory = MikasaErrorCategory.API_ERROR,
                                fallbackUserMessage = err.message ?: "Camera frame analyze nahi ho paya."
                            )
                            cameraVisionService.recordAnalysisFailure(mikasaErr)
                            triggerAvatarError()
                            _uiEvents.tryEmit(mikasaErr.userMessage)
                        }
                    }
                }
            } catch (t: Throwable) {
                MikasaLogger.e("MikasaViewModel", "Camera frame analysis coroutine error", t)
                val mikasaErr = MikasaError.fromThrowable(
                    throwable = t,
                    fallbackCategory = MikasaErrorCategory.CAMERA_ERROR,
                    fallbackUserMessage = "Camera frame analyze karte waqt error aaya."
                )
                cameraVisionService.recordAnalysisFailure(mikasaErr)
                triggerAvatarError()
                _uiEvents.tryEmit(mikasaErr.userMessage)
            }
        }
    }

    fun askCameraVoiceQuestion(onTranscriptReady: (String) -> Unit) {
        val s = settings.value
        if (!s.voiceEnabled) {
            _uiEvents.tryEmit("Voice disabled hai. Settings → Voice & Speech me enable karo.")
            return
        }
        val micState = voiceService.refreshMicPermission()
        if (micState != MicPermissionState.GRANTED) {
            _uiEvents.tryEmit("Microphone permission allow karo tabhi voice question chalega.")
            return
        }
        if (!voiceService.isSpeechRecognitionAvailable()) {
            _uiEvents.tryEmit("Speech recognition is device par available nahi hai.")
            return
        }
        voiceService.stopSpeaking()
        voiceService.startListening(
            language = s.voiceLanguage,
            onTranscript = { transcript ->
                onTranscriptReady(transcript)
            },
            onError = { err ->
                _uiEvents.tryEmit(err)
            }
        )
    }

    // Diagnostics Actions (13-Subsystem Self-Test)
    fun runSystemDiagnostics() {
        refreshPermissions()
        val report = diagnosticsService.runAllChecks(
            settings = settings.value,
            geminiDiagnostics = geminiDiagnostics.value,
            voiceState = voiceRuntimeState.value
        )
        _diagnosticsReport.value = report
    }

    fun testMicrophoneDiagnostic() {
        val item = diagnosticsService.checkMicrophoneDiagnostic()
        if (item.status == DiagnosticStatus.PASS) triggerAvatarSuccess() else triggerAvatarError()
        _uiEvents.tryEmit("${item.name}: ${item.status.label} — ${item.summary}. ${item.reason}")
        runSystemDiagnostics()
    }

    fun testCameraDiagnostic() {
        cameraVisionService.refreshCapabilityState()
        val item = diagnosticsService.checkCameraDiagnostic()
        if (item.status == DiagnosticStatus.PASS) triggerAvatarSuccess() else triggerAvatarError()
        _uiEvents.tryEmit("${item.name}: ${item.status.label} — ${item.summary}. ${item.reason}")
        runSystemDiagnostics()
    }

    fun handleDiagnosticFixAction(action: DiagnosticFixAction) {
        when (action) {
            DiagnosticFixAction.OPEN_SETTINGS -> _routeRequests.tryEmit("settings")
            DiagnosticFixAction.OPEN_PERMISSIONS -> {
                refreshPermissions()
                _routeRequests.tryEmit("permissions")
            }
            DiagnosticFixAction.OPEN_CAMERA_VISION -> {
                refreshCameraCapability()
                _routeRequests.tryEmit("camera_vision")
            }
            DiagnosticFixAction.OPEN_ACCESSIBILITY_SETTINGS -> {
                openPermissionSettings(PermissionDomain.ACCESSIBILITY)
            }
            DiagnosticFixAction.OPEN_BATTERY_SETTINGS -> {
                openBatteryOptimizationSettings()
            }
            DiagnosticFixAction.RETEST_GEMINI -> {
                viewModelScope.launch {
                    val diag = geminiConnectionService.testConnection()
                    if (diag.statusMessage.isNotBlank()) {
                        _uiEvents.tryEmit(diag.statusMessage)
                    }
                    runSystemDiagnostics()
                }
            }
            DiagnosticFixAction.NONE -> Unit
        }
    }

    private fun triggerAvatarSuccess() {
        avatarPulseJob?.cancel()
        _avatarError.value = false
        _avatarSuccess.value = true
        avatarPulseJob = viewModelScope.launch {
            delay(1800)
            _avatarSuccess.value = false
        }
    }

    private fun triggerAvatarError() {
        avatarPulseJob?.cancel()
        _avatarSuccess.value = false
        _avatarError.value = true
        avatarPulseJob = viewModelScope.launch {
            delay(1800)
            _avatarError.value = false
        }
    }

    override fun onCleared() {
        super.onCleared()
        avatarPulseJob?.cancel()
        wakeTurnInFlight.set(false)
        cameraVisionService.releaseResources()
        networkMonitor.unregister()
        flashlightService.unregisterTorchObserver()
        voiceService.release()
    }
}
