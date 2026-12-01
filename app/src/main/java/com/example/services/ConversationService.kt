package com.example.services

import android.content.Context
import com.example.types.AIErrorType
import com.example.types.AIRequestConfig
import com.example.types.AIStreamEvent
import com.example.types.AssistantStatus
import com.example.types.CommandExecutionResult
import com.example.types.CommandIntent
import com.example.types.GeminiConnectionStatus
import com.example.types.InlineImagePart
import com.example.types.MemoryConsentProposal
import com.example.types.MemorySaveResult
import com.example.types.Message
import com.example.types.MessageRole
import com.example.types.MessageStatus
import com.example.types.ParsedCommand
import com.example.types.ProactiveSuggestion
import com.example.types.VoiceSessionState
import com.example.utils.Constants
import com.example.utils.MikasaError
import com.example.utils.MikasaErrorCategory
import com.example.utils.SmartSuggestion
import com.example.utils.StreamingSpeechBuffer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class ConversationService(
    private val context: Context,
    private val aiServiceRegistry: AIServiceRegistry,
    private val settingsService: SettingsService,
    private val memoryService: MemoryService,
    private val commandRouter: CommandRouter,
    private val voiceService: VoiceService,
    private val geminiConnectionService: GeminiConnectionService? = null,
    private val smartSuggestionEngine: SmartSuggestionEngine = SmartSuggestionEngine(),
    private val contextManager: ContextManager? = null,
    private val geminiClient: GeminiClient = GeminiClient(),
    private val imagePreprocessor: ImagePreprocessor? = ImagePreprocessor(context),
    private val isCameraActiveProvider: () -> Boolean = { false }
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val historyFile = File(context.filesDir, "mikasa_chat_history.json")

    private val _messages = MutableStateFlow<List<Message>>(emptyList())
    val messages: StateFlow<List<Message>> = _messages.asStateFlow()

    private val _isStreaming = MutableStateFlow(false)
    val isStreaming: StateFlow<Boolean> = _isStreaming.asStateFlow()

    private val _status = MutableStateFlow(AssistantStatus.ONLINE)
    val status: StateFlow<AssistantStatus> = _status.asStateFlow()

    private val _smartSuggestions = MutableStateFlow(Constants.BASE_SMART_SUGGESTIONS)
    val smartSuggestions: StateFlow<List<SmartSuggestion>> = _smartSuggestions.asStateFlow()

    private val _pendingMemoryConsent = MutableStateFlow<MemoryConsentProposal?>(null)
    val pendingMemoryConsent: StateFlow<MemoryConsentProposal?> = _pendingMemoryConsent.asStateFlow()

    private val _proactiveSuggestion = MutableStateFlow<ProactiveSuggestion?>(null)
    val proactiveSuggestion: StateFlow<ProactiveSuggestion?> = _proactiveSuggestion.asStateFlow()

    private val _navigationEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val navigationEvents: SharedFlow<String> = _navigationEvents.asSharedFlow()

    private var activeGenerationJob: Job? = null
    private var userTurnCounter: Int = 0

    init {
        scope.launch {
            val loaded = withContext(Dispatchers.IO) { loadHistoryFromDisk() }
            _messages.value = loaded
            userTurnCounter = loaded.count { it.role == MessageRole.USER }
            refreshSuggestions(loaded)
        }
        scope.launch {
            settingsService.settings.collect { currentSettings ->
                voiceService.applyVoiceSettings(currentSettings.toVoiceSettings())
                refreshAssistantStatus()
            }
        }
        scope.launch {
            voiceService.runtimeState.collect {
                refreshAssistantStatus()
            }
        }
        scope.launch {
            geminiConnectionService?.diagnostics?.collect {
                refreshAssistantStatus()
            }
        }
    }

    private fun refreshAssistantStatus() {
        val voiceState = voiceService.runtimeState.value.sessionState
        val connStatus = geminiConnectionService?.getConnectionStatus()
        _status.value = when {
            voiceState == VoiceSessionState.LISTENING -> AssistantStatus.LISTENING
            _isStreaming.value || voiceState == VoiceSessionState.THINKING -> AssistantStatus.THINKING
            voiceState == VoiceSessionState.SPEAKING -> AssistantStatus.SPEAKING
            !settingsService.settings.value.hasApiKey -> AssistantStatus.API_KEY_MISSING
            connStatus != null && connStatus != GeminiConnectionStatus.CONNECTED &&
                connStatus != GeminiConnectionStatus.VALIDATING -> AssistantStatus.API_KEY_MISSING
            else -> AssistantStatus.ONLINE
        }
    }

    fun sendMessage(
        rawText: String,
        forceSpeakResponse: Boolean = false,
        onVoiceTurnComplete: (() -> Unit)? = null,
        attachmentUri: String? = null,
        attachmentLabel: String? = null
    ) {
        val text = rawText.trim()
        if ((text.isEmpty() && attachmentUri.isNullOrBlank()) || _isStreaming.value) return

        voiceService.stopSpeaking()
        userTurnCounter++

        val effectiveContent = text.ifEmpty { "Shared an image with Mikasa" }
        val userMessage = Message(
            role = MessageRole.USER,
            content = effectiveContent,
            status = MessageStatus.SENT,
            attachmentUri = attachmentUri,
            attachmentLabel = attachmentLabel
        )

        scope.launch {
            val currentSettings = settingsService.settings.value
            val commandResult = if (!attachmentUri.isNullOrBlank()) {
                CommandExecutionResult.HandledByAI(
                    intent = CommandIntent.GENERAL_CHAT,
                    enrichedPrompt = effectiveContent
                )
            } else {
                commandRouter.routeAndExecute(effectiveContent)
            }
            handleCommandRoutingResult(
                commandResult = commandResult,
                userMessage = userMessage,
                rawPrompt = effectiveContent,
                currentSettings = currentSettings,
                forceSpeakResponse = forceSpeakResponse,
                onVoiceTurnComplete = onVoiceTurnComplete,
                attachmentUri = attachmentUri
            )
        }
    }

    fun executeConfirmedCommand(
        parsedCommand: ParsedCommand,
        forceSpeakResponse: Boolean = false,
        onVoiceTurnComplete: (() -> Unit)? = null
    ) {
        scope.launch {
            val currentSettings = settingsService.settings.value
            val result = commandRouter.executeParsed(parsedCommand, bypassConfirmation = true)
            handleCommandRoutingResult(
                commandResult = result,
                userMessage = null,
                rawPrompt = parsedCommand.rawInput,
                currentSettings = currentSettings,
                forceSpeakResponse = forceSpeakResponse,
                onVoiceTurnComplete = onVoiceTurnComplete
            )
        }
    }

    fun notifyActionCancelled(parsedCommand: ParsedCommand) {
        val cancelReply = Message(
            role = MessageRole.ASSISTANT,
            content = "Theek hai, action cancel kar diya.",
            status = MessageStatus.SENT,
            detectedIntent = parsedCommand.intent,
            isCommandFallback = true
        )
        val updated = _messages.value + cancelReply
        _messages.value = updated
        persistAsync(updated)
    }

    suspend fun acceptMemoryConsent(): MemorySaveResult? {
        val proposal = _pendingMemoryConsent.value ?: return null
        _pendingMemoryConsent.value = null
        return memoryService.addMemoryDetailed(
            type = proposal.type,
            content = proposal.content,
            preferenceKey = proposal.preferenceKey,
            isPinned = true,
            respectPausedState = true,
            memoryEnabled = settingsService.settings.value.memoryEnabled
        )
    }

    fun dismissMemoryConsent() {
        _pendingMemoryConsent.value = null
    }

    fun dismissProactiveSuggestion(id: String) {
        smartSuggestionEngine.dismissSuggestion(id)
        _proactiveSuggestion.value = null
    }

    fun clearProactiveSuggestion() {
        _proactiveSuggestion.value = null
    }

    private fun handleCommandRoutingResult(
        commandResult: CommandExecutionResult,
        userMessage: Message?,
        rawPrompt: String,
        currentSettings: com.example.types.AppSettings,
        forceSpeakResponse: Boolean,
        onVoiceTurnComplete: (() -> Unit)?,
        attachmentUri: String? = null
    ) {
        val historyBeforePrompt = _messages.value
        val baseHistory = if (userMessage != null) historyBeforePrompt + userMessage else historyBeforePrompt

        when (commandResult) {
            is CommandExecutionResult.ExecutedNatively -> {
                val reply = Message(
                    role = MessageRole.ASSISTANT,
                    content = commandResult.message,
                    status = MessageStatus.SENT,
                    detectedIntent = commandResult.intent,
                    isCommandFallback = true
                )
                val updated = baseHistory + reply
                _messages.value = updated
                refreshSuggestions(updated)
                persistAsync(updated)
                commandResult.navigationRoute?.let { _navigationEvents.tryEmit(it) }
                speakIfEnabled(reply.content, currentSettings, forceSpeakResponse, onVoiceTurnComplete)
            }

            is CommandExecutionResult.ConfirmationRequired -> {
                val confirmPrompt = Message(
                    role = MessageRole.ASSISTANT,
                    content = commandResult.promptMessage,
                    status = MessageStatus.SENT,
                    detectedIntent = commandResult.parsedCommand.intent,
                    isCommandFallback = true
                )
                val updated = baseHistory + confirmPrompt
                _messages.value = updated
                refreshSuggestions(updated)
                persistAsync(updated)
                speakIfEnabled(commandResult.promptMessage, currentSettings, forceSpeakResponse, onVoiceTurnComplete)
            }

            is CommandExecutionResult.PermissionRequired -> {
                val permReply = Message(
                    role = MessageRole.ASSISTANT,
                    content = commandResult.message,
                    status = MessageStatus.SENT,
                    detectedIntent = commandResult.intent,
                    isCommandFallback = true,
                    permissionDomainName = commandResult.permissionDomainName
                )
                val updated = baseHistory + permReply
                _messages.value = updated
                refreshSuggestions(updated)
                persistAsync(updated)
                speakIfEnabled(permReply.content, currentSettings, forceSpeakResponse, onVoiceTurnComplete)
            }

            is CommandExecutionResult.UnsupportedInPhase1 -> {
                val fallbackReply = Message(
                    role = MessageRole.ASSISTANT,
                    content = commandResult.message,
                    status = MessageStatus.SENT,
                    detectedIntent = commandResult.intent,
                    isCommandFallback = true
                )
                val updated = baseHistory + fallbackReply
                _messages.value = updated
                refreshSuggestions(updated)
                persistAsync(updated)
                speakIfEnabled(fallbackReply.content, currentSettings, forceSpeakResponse, onVoiceTurnComplete)
            }

            is CommandExecutionResult.HandledByAI -> {
                val promptToSend = commandResult.enrichedPrompt ?: rawPrompt
                val assistantPlaceholder = Message(
                    role = MessageRole.ASSISTANT,
                    content = "",
                    status = MessageStatus.STREAMING,
                    detectedIntent = commandResult.intent.takeIf { it != CommandIntent.GENERAL_CHAT },
                    modelUsed = currentSettings.modelId
                )
                val updated = baseHistory + assistantPlaceholder
                _messages.value = updated
                refreshSuggestions(updated)
                persistAsync(updated)

                // Pipeline: evaluate sparse proactive nudge + optional memory consent
                _proactiveSuggestion.value = smartSuggestionEngine.evaluateProactiveSuggestion(
                    userMessage = rawPrompt,
                    turnCount = userTurnCounter
                )
                scope.launch {
                    val consent = memoryService.analyzeTurnForMemory(rawPrompt, currentSettings.memoryEnabled)
                    if (consent != null && _pendingMemoryConsent.value == null) {
                        _pendingMemoryConsent.value = consent
                    }
                }

                if (commandResult.intent == CommandIntent.GENERATE_IMAGE && attachmentUri.isNullOrBlank()) {
                    startImageGenerationReply(
                        userPrompt = rawPrompt,
                        targetAssistantMessageId = assistantPlaceholder.id,
                        forceSpeakResponse = forceSpeakResponse,
                        onVoiceTurnComplete = onVoiceTurnComplete
                    )
                } else {
                    startStreamingReply(
                        historyForApi = historyBeforePrompt.takeLast(MAX_CONTEXT_TURNS),
                        userPrompt = promptToSend,
                        intent = commandResult.intent,
                        targetAssistantMessageId = assistantPlaceholder.id,
                        forceSpeakResponse = forceSpeakResponse,
                        onVoiceTurnComplete = onVoiceTurnComplete,
                        attachmentUri = attachmentUri
                    )
                }
            }
        }
    }

    private fun speakIfEnabled(
        text: String,
        currentSettings: com.example.types.AppSettings,
        forceSpeakResponse: Boolean,
        onVoiceTurnComplete: (() -> Unit)?
    ) {
        val wrappedFinish = {
            onVoiceTurnComplete?.invoke()
            voiceService.resumeWakeWordAfterTurn()
        }
        if ((currentSettings.autoSpeak || forceSpeakResponse) && currentSettings.voiceEnabled) {
            voiceService.speak(
                text = text,
                voiceSettings = currentSettings.toVoiceSettings(),
                onFinished = wrappedFinish
            )
        } else {
            wrappedFinish()
        }
    }

    fun regenerateLastResponse() {
        if (_isStreaming.value) return
        val current = _messages.value
        val lastUserIndex = current.indexOfLast { it.role == MessageRole.USER }
        if (lastUserIndex == -1) return

        val lastUserMessage = current[lastUserIndex]
        val historyBeforeUser = current.take(lastUserIndex).takeLast(MAX_CONTEXT_TURNS)

        scope.launch {
            val commandResult = if (!lastUserMessage.attachmentUri.isNullOrBlank()) {
                CommandExecutionResult.HandledByAI(
                    intent = CommandIntent.GENERAL_CHAT,
                    enrichedPrompt = lastUserMessage.content
                )
            } else {
                commandRouter.routeAndExecute(lastUserMessage.content)
            }
            if (commandResult !is CommandExecutionResult.HandledByAI) return@launch

            val currentSettings = settingsService.settings.value
            val assistantPlaceholder = Message(
                role = MessageRole.ASSISTANT,
                content = "",
                status = MessageStatus.STREAMING,
                detectedIntent = commandResult.intent.takeIf { it != CommandIntent.GENERAL_CHAT },
                modelUsed = currentSettings.modelId
            )
            val updated = current.take(lastUserIndex + 1) + assistantPlaceholder
            _messages.value = updated
            persistAsync(updated)

            startStreamingReply(
                historyForApi = historyBeforeUser,
                userPrompt = commandResult.enrichedPrompt ?: lastUserMessage.content,
                intent = commandResult.intent,
                targetAssistantMessageId = assistantPlaceholder.id,
                forceSpeakResponse = false,
                onVoiceTurnComplete = null,
                attachmentUri = lastUserMessage.attachmentUri
            )
        }
    }

    fun stopGeneration() {
        activeGenerationJob?.cancel()
        activeGenerationJob = null
        _isStreaming.value = false
        voiceService.markThinking(false)

        val updated = _messages.value.map { msg ->
            if (msg.status == MessageStatus.STREAMING) {
                if (msg.content.isBlank()) {
                    msg.copy(content = "Response rok diya gaya.", status = MessageStatus.SENT)
                } else {
                    msg.copy(status = MessageStatus.SENT)
                }
            } else {
                msg
            }
        }
        _messages.value = updated
        persistAsync(updated)
        refreshAssistantStatus()
    }

    fun interruptForUserSpeech() {
        activeGenerationJob?.cancel()
        activeGenerationJob = null
        _isStreaming.value = false
        voiceService.interruptCurrentTurn()

        val updated = _messages.value.map { msg ->
            if (msg.status == MessageStatus.STREAMING) {
                msg.copy(
                    content = msg.content.ifBlank { "(Interrupted)" },
                    status = MessageStatus.SENT
                )
            } else {
                msg
            }
        }
        _messages.value = updated
        persistAsync(updated)
        refreshAssistantStatus()
    }

    fun clearConversation() {
        activeGenerationJob?.cancel()
        activeGenerationJob = null
        _isStreaming.value = false
        voiceService.markThinking(false)
        voiceService.stopSpeaking()
        _messages.value = emptyList()
        _pendingMemoryConsent.value = null
        _proactiveSuggestion.value = null
        _smartSuggestions.value = Constants.BASE_SMART_SUGGESTIONS
        scope.launch(Dispatchers.IO) {
            if (historyFile.exists()) historyFile.delete()
        }
        refreshAssistantStatus()
    }

    fun repeatLastAssistantMessage(onFinished: (() -> Unit)? = null) {
        val lastReply = _messages.value
            .lastOrNull { it.role == MessageRole.ASSISTANT && it.content.isNotBlank() }
            ?.content
            ?: return
        val s = settingsService.settings.value
        if (!s.voiceEnabled) return
        voiceService.speak(lastReply, s.toVoiceSettings(), onFinished = onFinished)
    }

    fun appendVoiceTranscriptPair(userText: String, assistantText: String) {
        val cleanUser = userText.trim()
        val cleanAssistant = assistantText.trim()
        if (cleanUser.isBlank() && cleanAssistant.isBlank()) return
        val additions = buildList {
            if (cleanUser.isNotBlank()) {
                add(
                    Message(
                        role = MessageRole.USER,
                        content = cleanUser,
                        status = MessageStatus.SENT
                    )
                )
            }
            if (cleanAssistant.isNotBlank()) {
                add(
                    Message(
                        role = MessageRole.ASSISTANT,
                        content = cleanAssistant,
                        status = MessageStatus.SENT,
                        modelUsed = "Gemini Live"
                    )
                )
            }
        }
        val updated = _messages.value + additions
        _messages.value = updated
        refreshSuggestions(updated)
        persistAsync(updated)
    }

    private fun startImageGenerationReply(
        userPrompt: String,
        targetAssistantMessageId: String,
        forceSpeakResponse: Boolean,
        onVoiceTurnComplete: (() -> Unit)?
    ) {
        activeGenerationJob?.cancel()
        _isStreaming.value = true
        voiceService.markThinking(true)
        refreshAssistantStatus()

        activeGenerationJob = scope.launch {
            val currentSettings = settingsService.settings.value
            val apiKey = settingsService.resolveActiveApiKey().key.trim()
            if (apiKey.isBlank()) {
                val errMsg = Constants.ERROR_MISSING_API_KEY
                voiceService.markThinking(false)
                updateAssistantMessage(
                    id = targetAssistantMessageId,
                    content = errMsg,
                    status = MessageStatus.ERROR,
                    errorType = AIErrorType.MISSING_API_KEY
                )
                persistAsync(_messages.value)
                onVoiceTurnComplete?.invoke()
                _isStreaming.value = false
                refreshAssistantStatus()
                return@launch
            }

            try {
                val outputDir = File(context.filesDir, "generated_images")
                when (val outcome = geminiClient.generateImage(userPrompt, apiKey, outputDir)) {
                    is GeminiImageOutcome.Success -> {
                        geminiConnectionService?.recordChatSuccess()
                        voiceService.recordGeminiResponseReceived()
                        voiceService.markThinking(false)
                        updateAssistantMessage(
                            id = targetAssistantMessageId,
                            content = outcome.caption,
                            status = MessageStatus.SENT,
                            errorType = null,
                            attachmentUri = outcome.imageUri,
                            attachmentLabel = "Generated by Mikasa AI"
                        )
                        persistAsync(_messages.value)
                        refreshSuggestions(_messages.value)
                        val latestSettings = settingsService.settings.value
                        speakIfEnabled(
                            text = outcome.caption,
                            currentSettings = latestSettings,
                            forceSpeakResponse = forceSpeakResponse,
                            onVoiceTurnComplete = onVoiceTurnComplete
                        )
                    }

                    is GeminiImageOutcome.Failure -> {
                        voiceService.markThinking(false)
                        geminiConnectionService?.recordChatFailure(
                            outcome.error.aiErrorType,
                            outcome.error.userMessage
                        )
                        updateAssistantMessage(
                            id = targetAssistantMessageId,
                            content = outcome.error.userMessage,
                            status = MessageStatus.ERROR,
                            errorType = outcome.error.aiErrorType
                        )
                        persistAsync(_messages.value)
                        onVoiceTurnComplete?.invoke()
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                _isStreaming.value = false
                voiceService.markThinking(false)
                refreshAssistantStatus()
            }
        }
    }

    private fun startStreamingReply(
        historyForApi: List<Message>,
        userPrompt: String,
        intent: CommandIntent,
        targetAssistantMessageId: String,
        forceSpeakResponse: Boolean,
        onVoiceTurnComplete: (() -> Unit)?,
        attachmentUri: String? = null,
        preloadedImages: List<InlineImagePart> = emptyList()
    ) {
        activeGenerationJob?.cancel()
        _isStreaming.value = true
        voiceService.markThinking(true)
        refreshAssistantStatus()

        activeGenerationJob = scope.launch {
            val currentSettings = settingsService.settings.value

            val resolvedImages = mutableListOf<InlineImagePart>().apply { addAll(preloadedImages) }
            if (!attachmentUri.isNullOrBlank() && resolvedImages.isEmpty()) {
                val preprocessResult = imagePreprocessor?.preprocessUri(attachmentUri)
                when (preprocessResult) {
                    is ImagePreprocessResult.Success -> resolvedImages.add(preprocessResult.image.toInlineImagePart())
                    is ImagePreprocessResult.Failure -> {
                        voiceService.markThinking(false)
                        updateAssistantMessage(
                            id = targetAssistantMessageId,
                            content = preprocessResult.error.userMessage,
                            status = MessageStatus.ERROR,
                            errorType = AIErrorType.UNKNOWN
                        )
                        persistAsync(_messages.value)
                        onVoiceTurnComplete?.invoke()
                        _isStreaming.value = false
                        refreshAssistantStatus()
                        return@launch
                    }
                    null -> Unit
                }
            }

            if (geminiConnectionService != null) {
                var connStatus = geminiConnectionService.getConnectionStatus()
                if ((connStatus == GeminiConnectionStatus.VALIDATING ||
                        connStatus == GeminiConnectionStatus.NETWORK_ERROR) &&
                    currentSettings.hasApiKey
                ) {
                    connStatus = geminiConnectionService.testConnection().status
                }

                if (connStatus != GeminiConnectionStatus.CONNECTED) {
                    val diag = geminiConnectionService.diagnostics.value
                    val (errType, errMsg) = when (connStatus) {
                        GeminiConnectionStatus.NOT_CONFIGURED ->
                            AIErrorType.MISSING_API_KEY to Constants.ERROR_MISSING_API_KEY
                        GeminiConnectionStatus.INVALID_KEY ->
                            AIErrorType.INVALID_API_KEY to Constants.ERROR_INVALID_API_KEY
                        GeminiConnectionStatus.MODEL_UNAVAILABLE ->
                            AIErrorType.MODEL_UNAVAILABLE to (diag.statusMessage.ifBlank { Constants.ERROR_MODEL_UNAVAILABLE })
                        GeminiConnectionStatus.QUOTA_ERROR ->
                            AIErrorType.RATE_LIMITED to Constants.ERROR_RATE_LIMIT
                        GeminiConnectionStatus.NETWORK_ERROR ->
                            AIErrorType.NETWORK_ERROR to Constants.ERROR_NETWORK
                        else ->
                            AIErrorType.SERVICE_UNAVAILABLE to (diag.statusMessage.ifBlank { Constants.ERROR_AI_UNAVAILABLE })
                    }
                    voiceService.markThinking(false)
                    updateAssistantMessage(
                        id = targetAssistantMessageId,
                        content = errMsg,
                        status = MessageStatus.ERROR,
                        errorType = errType
                    )
                    persistAsync(_messages.value)
                    if (forceSpeakResponse && currentSettings.voiceEnabled) {
                        voiceService.speak(
                            text = errMsg,
                            voiceSettings = currentSettings.toVoiceSettings(),
                            onFinished = onVoiceTurnComplete
                        )
                    } else {
                        onVoiceTurnComplete?.invoke()
                    }
                    _isStreaming.value = false
                    refreshAssistantStatus()
                    return@launch
                }
            }

            val apiKey = settingsService.getDecryptedGeminiApiKey()
            // Pipeline: retrieve only relevant memories for this prompt + intent
            val memoryContext = memoryService.buildPromptContextForTurn(
                userMessage = userPrompt,
                intent = intent,
                memoryEnabled = currentSettings.memoryEnabled
            )
            val shortTermContext = contextManager?.buildPromptContext().orEmpty()
            val langHint = if (currentSettings.voiceLanguage == com.example.types.VoiceLanguage.OTHER) {
                com.example.utils.LanguageDetector.findProfileByTag(currentSettings.preferredLanguageTag)?.displayName
                    ?: currentSettings.preferredLanguageTag
            } else {
                currentSettings.voiceLanguage.label
            }
            val systemInstruction = Constants.buildSystemInstruction(
                assistantName = currentSettings.assistantName,
                preferredUserName = currentSettings.preferredUserName,
                responseStyle = currentSettings.responseStyle,
                memoryContext = memoryContext,
                shortTermContext = shortTermContext,
                languageHint = langHint,
                hasVisualInput = resolvedImages.isNotEmpty()
            )
            val maxTokens = when (currentSettings.responseStyle) {
                com.example.types.ResponseStyle.CONCISE -> 600
                com.example.types.ResponseStyle.BALANCED -> 1400
                com.example.types.ResponseStyle.DETAILED -> 2600
            }

            val config = AIRequestConfig(
                modelId = currentSettings.modelId,
                temperature = currentSettings.temperature,
                maxOutputTokens = maxTokens,
                systemInstruction = systemInstruction,
                enableWebSearch = resolvedImages.isEmpty() && GeminiClient.shouldUseWebSearch(userPrompt, intent),
                inlineImages = resolvedImages
            )

            val aiService = aiServiceRegistry.getService(currentSettings.aiProvider)
            val accumulated = StringBuilder()
            val shouldSpeakTurn = (currentSettings.autoSpeak || forceSpeakResponse) && currentSettings.voiceEnabled
            val speechBuffer = if (shouldSpeakTurn) StreamingSpeechBuffer() else null
            var streamingTurnId = 0L
            var streamingSpeechDisqualified = false
            var streamingSpeechInitialized = false

            try {
                aiService.streamChatReply(
                    history = historyForApi,
                    userPrompt = userPrompt,
                    config = config,
                    apiKey = apiKey
                ).collect { event ->
                    when (event) {
                        is AIStreamEvent.Chunk -> {
                            accumulated.append(event.deltaText)
                            val partialText = accumulated.toString()
                            updateAssistantMessage(
                                id = targetAssistantMessageId,
                                content = partialText,
                                status = MessageStatus.STREAMING,
                                errorType = null
                            )
                            if (speechBuffer != null && !streamingSpeechDisqualified) {
                                val trimmedStart = partialText.trimStart()
                                if (trimmedStart.startsWith("{") || trimmedStart.startsWith("```json")) {
                                    streamingSpeechDisqualified = true
                                    speechBuffer.clear()
                                    if (streamingTurnId > 0L) {
                                        voiceService.stopSpeaking()
                                        streamingTurnId = 0L
                                    }
                                } else {
                                    val completedSentences = speechBuffer.append(event.deltaText)
                                    if (!streamingSpeechInitialized &&
                                        completedSentences.isNotEmpty() &&
                                        trimmedStart.length >= 6
                                    ) {
                                        streamingSpeechInitialized = true
                                        streamingTurnId = voiceService.beginStreamingSpeech(
                                            voiceSettings = currentSettings.toVoiceSettings(),
                                            onFinished = {
                                                onVoiceTurnComplete?.invoke()
                                                voiceService.resumeWakeWordAfterTurn()
                                            }
                                        )
                                    }
                                    if (streamingTurnId > 0L && completedSentences.isNotEmpty()) {
                                        completedSentences.forEach { sentence ->
                                            voiceService.enqueueStreamingSpeechChunk(streamingTurnId, sentence)
                                        }
                                    }
                                }
                            }
                        }

                        is AIStreamEvent.Completed -> {
                            val finalContent = event.fullText.ifBlank { accumulated.toString() }
                            geminiConnectionService?.recordChatSuccess()
                            voiceService.recordGeminiResponseReceived()
                            voiceService.markThinking(false)

                            val structuredResult = if (finalContent.trim().startsWith("{") ||
                                finalContent.trim().startsWith("```json")
                            ) {
                                commandRouter.executeStructuredJson(finalContent, userPrompt)
                            } else {
                                null
                            }

                            val (displayText, navRoute, permDomain) = when (structuredResult) {
                                is CommandExecutionResult.ExecutedNatively ->
                                    Triple(structuredResult.message, structuredResult.navigationRoute, null)
                                is CommandExecutionResult.PermissionRequired ->
                                    Triple(structuredResult.message, null, structuredResult.permissionDomainName)
                                is CommandExecutionResult.ConfirmationRequired ->
                                    Triple(structuredResult.promptMessage, null, null)
                                is CommandExecutionResult.UnsupportedInPhase1 ->
                                    Triple(structuredResult.message, null, null)
                                else -> Triple(finalContent, null, null)
                            }

                            updateAssistantMessage(
                                id = targetAssistantMessageId,
                                content = displayText,
                                status = MessageStatus.SENT,
                                errorType = null,
                                permissionDomainName = permDomain
                            )
                            persistAsync(_messages.value)
                            refreshSuggestions(_messages.value)
                            navRoute?.let { _navigationEvents.tryEmit(it) }

                            val latestSettings = settingsService.settings.value
                            if (structuredResult == null && streamingTurnId > 0L && speechBuffer != null) {
                                val remainingSentences = speechBuffer.flush()
                                remainingSentences.forEach { sentence ->
                                    voiceService.enqueueStreamingSpeechChunk(streamingTurnId, sentence)
                                }
                                voiceService.finishStreamingSpeech(streamingTurnId)
                            } else {
                                if (streamingTurnId > 0L) {
                                    voiceService.stopSpeaking()
                                }
                                speakIfEnabled(
                                    text = displayText,
                                    currentSettings = latestSettings,
                                    forceSpeakResponse = forceSpeakResponse,
                                    onVoiceTurnComplete = onVoiceTurnComplete
                                )
                            }
                        }

                        is AIStreamEvent.Error -> {
                            speechBuffer?.clear()
                            if (streamingTurnId > 0L) {
                                voiceService.stopSpeaking()
                            }
                            voiceService.markThinking(false)
                            geminiConnectionService?.recordChatFailure(event.type, event.userFriendlyMessage)
                            updateAssistantMessage(
                                id = targetAssistantMessageId,
                                content = event.userFriendlyMessage,
                                status = MessageStatus.ERROR,
                                errorType = event.type
                            )
                            persistAsync(_messages.value)
                            if (forceSpeakResponse && currentSettings.voiceEnabled) {
                                voiceService.speak(
                                    text = event.userFriendlyMessage,
                                    voiceSettings = currentSettings.toVoiceSettings(),
                                    onFinished = onVoiceTurnComplete
                                )
                            } else {
                                onVoiceTurnComplete?.invoke()
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                _isStreaming.value = false
                voiceService.markThinking(false)
                refreshAssistantStatus()
            }
        }
    }

    private fun updateAssistantMessage(
        id: String,
        content: String,
        status: MessageStatus,
        errorType: AIErrorType?,
        permissionDomainName: String? = null,
        attachmentUri: String? = null,
        attachmentLabel: String? = null
    ) {
        _messages.value = _messages.value.map { msg ->
            if (msg.id == id) {
                msg.copy(
                    content = content,
                    status = status,
                    errorType = errorType,
                    permissionDomainName = permissionDomainName ?: msg.permissionDomainName,
                    attachmentUri = attachmentUri ?: msg.attachmentUri,
                    attachmentLabel = attachmentLabel ?: msg.attachmentLabel
                )
            } else {
                msg
            }
        }
    }

    suspend fun analyzeCameraFrame(
        question: String,
        image: InlineImagePart
    ): Result<String> {
        val currentSettings = settingsService.settings.value
        val apiKey = settingsService.getDecryptedGeminiApiKey().trim()
        if (apiKey.isBlank()) {
            return Result.failure(IllegalStateException(Constants.ERROR_MISSING_API_KEY))
        }
        val cleanQuestion = question.trim().ifBlank {
            "Is camera frame me kya dikh raha hai? Clear aur helpful Hinglish me 1-3 short sentences me batao."
        }
        val langHint = if (currentSettings.voiceLanguage == com.example.types.VoiceLanguage.OTHER) {
            com.example.utils.LanguageDetector.findProfileByTag(currentSettings.preferredLanguageTag)?.displayName
                ?: currentSettings.preferredLanguageTag
        } else {
            currentSettings.voiceLanguage.label
        }
        val systemInstruction = Constants.buildSystemInstruction(
            assistantName = currentSettings.assistantName,
            preferredUserName = currentSettings.preferredUserName,
            responseStyle = com.example.types.ResponseStyle.CONCISE,
            memoryContext = "",
            shortTermContext = contextManager?.buildPromptContext().orEmpty(),
            languageHint = langHint,
            hasVisualInput = true
        )
        val safeModel = currentSettings.modelId.trim().removePrefix("models/").ifBlank { "gemini-2.5-flash" }
        val config = AIRequestConfig(
            modelId = safeModel,
            temperature = currentSettings.temperature.coerceAtMost(0.6f),
            maxOutputTokens = 450,
            systemInstruction = systemInstruction,
            enableWebSearch = false,
            inlineImages = listOf(image)
        )
        val payload = geminiClient.buildGenerateContentPayload(
            history = emptyList(),
            userPrompt = cleanQuestion,
            config = config
        )
        val request = geminiClient.buildRequest(
            url = geminiClient.generateContentUrl(safeModel),
            apiKey = apiKey,
            payloadJson = payload
        )
        return when (val res = geminiClient.sendRequestWithRetry(request, maxAttempts = 2)) {
            is GeminiHttpResult.Success -> {
                val parsed = geminiClient.parseResponse(res.body)?.trim().orEmpty()
                if (parsed.isBlank()) {
                    Result.failure(IllegalStateException(Constants.ERROR_AI_UNAVAILABLE))
                } else {
                    geminiConnectionService?.recordChatSuccess()
                    voiceService.recordGeminiResponseReceived()
                    Result.success(parsed)
                }
            }
            is GeminiHttpResult.Failure -> {
                geminiConnectionService?.recordChatFailure(res.error.aiErrorType, res.error.userMessage)
                Result.failure(IllegalStateException(res.error.userMessage))
            }
        }
    }

    fun refreshSmartSuggestionsNow() {
        refreshSuggestions(_messages.value)
    }

    private fun refreshSuggestions(history: List<Message>) {
        _smartSuggestions.value = smartSuggestionEngine.generateContextualChips(
            history = history,
            isCameraActive = isCameraActiveProvider(),
            isYouTubeActive = contextManager?.isYouTubeContextActive() == true
        )
    }

    private fun persistAsync(messages: List<Message>) {
        val snapshot = messages
            .filter { it.status != MessageStatus.STREAMING }
            .takeLast(MAX_PERSISTED_MESSAGES)
        scope.launch(Dispatchers.IO) {
            try {
                val array = JSONArray()
                snapshot.forEach { msg ->
                    array.put(
                        JSONObject().apply {
                            put("id", msg.id)
                            put("role", msg.role.name)
                            put("content", msg.content)
                            put("timestampMillis", msg.timestampMillis)
                            put("status", msg.status.name)
                            put("detectedIntent", msg.detectedIntent?.name ?: "")
                            put("isCommandFallback", msg.isCommandFallback)
                            put("errorType", msg.errorType?.name ?: "")
                            put("modelUsed", msg.modelUsed ?: "")
                            put("permissionDomainName", msg.permissionDomainName ?: "")
                            put("attachmentUri", msg.attachmentUri ?: "")
                            put("attachmentLabel", msg.attachmentLabel ?: "")
                        }
                    )
                }
                historyFile.writeText(array.toString())
            } catch (_: Exception) {
                // Non-fatal persistence error
            }
        }
    }

    private fun loadHistoryFromDisk(): List<Message> {
        return try {
            if (!historyFile.exists()) return emptyList()
            val array = JSONArray(historyFile.readText())
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val role = runCatching { MessageRole.valueOf(obj.getString("role")) }
                        .getOrDefault(MessageRole.USER)
                    val status = runCatching { MessageStatus.valueOf(obj.getString("status")) }
                        .getOrDefault(MessageStatus.SENT)
                    val intentRaw = obj.optString("detectedIntent", "")
                    val intent = if (intentRaw.isNotBlank()) {
                        runCatching { CommandIntent.valueOf(intentRaw) }.getOrNull()
                    } else null
                    val errRaw = obj.optString("errorType", "")
                    val errType = if (errRaw.isNotBlank()) {
                        runCatching { AIErrorType.valueOf(errRaw) }.getOrNull()
                    } else null
                    val modelRaw = obj.optString("modelUsed", "").ifBlank { null }
                    val permDomainRaw = obj.optString("permissionDomainName", "").ifBlank { null }
                    val attachUriRaw = obj.optString("attachmentUri", "").ifBlank { null }
                    val attachLabelRaw = obj.optString("attachmentLabel", "").ifBlank { null }

                    add(
                        Message(
                            id = obj.getString("id"),
                            role = role,
                            content = obj.getString("content"),
                            timestampMillis = obj.optLong("timestampMillis", System.currentTimeMillis()),
                            status = if (status == MessageStatus.STREAMING) MessageStatus.SENT else status,
                            detectedIntent = intent,
                            isCommandFallback = obj.optBoolean("isCommandFallback", false),
                            errorType = errType,
                            modelUsed = modelRaw,
                            permissionDomainName = permDomainRaw,
                            attachmentUri = attachUriRaw,
                            attachmentLabel = attachLabelRaw
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    companion object {
        private const val MAX_PERSISTED_MESSAGES = 80
        private const val MAX_CONTEXT_TURNS = 12
    }
}
