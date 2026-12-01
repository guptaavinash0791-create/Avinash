package com.example.services

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.example.managers.AcousticBargeInMonitor
import com.example.types.ElevenLabsDiagnostics
import com.example.types.GeminiLiveStatus
import com.example.types.MicPermissionState
import com.example.types.MikasaVoiceProfile
import com.example.types.SystemVoiceProfile
import com.example.types.TestVoiceStatus
import com.example.types.TtsEngineProfile
import com.example.types.VoiceDebugEvent
import com.example.types.VoiceLanguage
import com.example.types.VoiceProviderType
import com.example.types.VoiceRuntimeState
import com.example.types.VoiceSessionState
import com.example.types.VoiceSettings
import com.example.utils.LanguageDetector
import com.example.utils.VoiceTurnQueueController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * High-level VoiceService coordinating SpeechRecognitionService, primary Android System TTS
 * (with engine selection, auto fallback, and 5 female voice profiles), optional Gemini Live Voice,
 * and AndroidWakeWordService.
 */
class VoiceService(
    private val context: Context,
    val ttsService: TextToSpeechService = AndroidTextToSpeechService(context),
    val speechService: SpeechRecognitionService = AndroidSpeechRecognitionService(context),
    val wakeWordService: WakeWordService = AndroidWakeWordService(context),
    val elevenLabsService: ElevenLabsTTSService = ElevenLabsTTSService(context),
    private val resolveElevenLabsKey: suspend () -> String = { "" },
    val geminiLiveService: GeminiLiveService = GeminiLiveService(context)
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    val isListening: StateFlow<Boolean> = speechService.isListening
    val availableVoices: StateFlow<List<SystemVoiceProfile>> = ttsService.availableVoices
    val availableEngines: StateFlow<List<TtsEngineProfile>> = ttsService.availableEngines
    val elevenLabsDiagnostics: StateFlow<ElevenLabsDiagnostics> = elevenLabsService.diagnostics
    val voiceDebugTrace: StateFlow<List<VoiceDebugEvent>> = elevenLabsService.debugTrace
    val wakeWordTriggers: SharedFlow<String> = wakeWordService.wakeTriggers

    private val _runtimeState = MutableStateFlow(
        VoiceRuntimeState(
            micPermission = computeMicPermissionState(wasDeniedOnce = false),
            isSpeechRecognitionAvailable = speechService.isAvailable(),
            isBatteryOptimizationIgnored = wakeWordService.isBatteryOptimizationIgnored()
        )
    )
    val runtimeState: StateFlow<VoiceRuntimeState> = _runtimeState.asStateFlow()

    private val turnController = VoiceTurnQueueController()
    private val bargeInMonitor = AcousticBargeInMonitor(context)
    private var onBargeInDetected: (() -> Unit)? = null
    private var lastAppliedVoiceSettings: VoiceSettings = VoiceSettings()
    private var micDeniedOnce = false

    init {
        scope.launch {
            val speechSignals = combine(
                speechService.isListening,
                speechService.partialTranscript,
                speechService.rmsAmplitude
            ) { listening, partial, amp ->
                Triple(listening, partial, amp)
            }
            val outputSignals = combine(
                ttsService.isSpeaking,
                ttsService.isPaused,
                elevenLabsService.isSpeaking,
                elevenLabsService.isPaused,
                ttsService.audioAmplitude
            ) { sysSpeaking, sysPaused, elSpeaking, elPaused, ttsAmp ->
                OutputVoiceSignals(
                    speaking = sysSpeaking || elSpeaking,
                    paused = sysPaused || elPaused,
                    ttsAmplitude = ttsAmp
                )
            }
            val wakeSignals = combine(
                wakeWordService.status,
                wakeWordService.isListeningActive,
                wakeWordService.detailMessage,
                wakeWordService.micState
            ) { status, active, detail, micState ->
                WakeVoiceSnapshot(status, active, detail, micState)
            }
            val liveSignals = combine(
                geminiLiveService.status,
                geminiLiveService.detailMessage,
                geminiLiveService.audioAmplitude,
                geminiLiveService.liveInputTranscript
            ) { liveStatus, liveDetail, liveAmp, liveInput ->
                LiveVoiceSnapshot(liveStatus, liveDetail, liveAmp, liveInput)
            }
            combine(speechSignals, outputSignals, wakeSignals, liveSignals) { speech, output, wake, live ->
                val liveSpeaking = live.status == GeminiLiveStatus.SPEAKING
                val liveListening = live.status == GeminiLiveStatus.LISTENING ||
                    live.status == GeminiLiveStatus.CONNECTED
                val combinedSpeaking = output.speaking || liveSpeaking
                val combinedListening = speech.first || liveListening
                val combinedPartial = if (live.status != GeminiLiveStatus.IDLE && live.inputTranscript.isNotBlank()) {
                    live.inputTranscript
                } else {
                    speech.second
                }
                val (combinedAmp, outputReactive) = when {
                    liveSpeaking -> live.amplitude to true
                    output.speaking -> output.ttsAmplitude to true
                    liveListening -> live.amplitude to false
                    speech.first -> speech.third to false
                    else -> 0f to false
                }
                CombinedVoiceSignals(
                    listening = combinedListening,
                    partial = combinedPartial,
                    amp = combinedAmp,
                    outputReactive = outputReactive,
                    speaking = combinedSpeaking,
                    paused = output.paused,
                    wakeStatus = wake.status,
                    wakeActive = wake.active,
                    wakeDetail = wake.detail,
                    wakeMicState = wake.micState,
                    liveStatus = live.status,
                    liveDetail = live.detail
                )
            }.collect { signals ->
                _isSpeaking.value = signals.speaking
                val current = _runtimeState.value
                val derivedSession = when {
                    signals.liveStatus == GeminiLiveStatus.CONNECTING -> VoiceSessionState.THINKING
                    signals.listening -> VoiceSessionState.LISTENING
                    signals.speaking -> VoiceSessionState.SPEAKING
                    signals.paused -> VoiceSessionState.PAUSED
                    current.sessionState == VoiceSessionState.INTERRUPTED -> VoiceSessionState.INTERRUPTED
                    current.sessionState == VoiceSessionState.THINKING -> VoiceSessionState.THINKING
                    current.sessionState == VoiceSessionState.ERROR -> VoiceSessionState.ERROR
                    else -> VoiceSessionState.IDLE
                }
                val derivedWakeMicState = when {
                    derivedSession == VoiceSessionState.LISTENING ||
                        derivedSession == VoiceSessionState.INTERRUPTED -> com.example.types.WakeMicState.COMMAND_LISTENING
                    derivedSession == VoiceSessionState.THINKING -> com.example.types.WakeMicState.PROCESSING
                    derivedSession == VoiceSessionState.SPEAKING -> com.example.types.WakeMicState.SPEAKING
                    signals.wakeMicState == com.example.types.WakeMicState.WAKE_WORD_DETECTED -> com.example.types.WakeMicState.WAKE_WORD_DETECTED
                    signals.wakeActive -> com.example.types.WakeMicState.WAKE_WORD_LISTENING
                    else -> com.example.types.WakeMicState.IDLE
                }
                _runtimeState.value = current.copy(
                    sessionState = derivedSession,
                    partialTranscript = signals.partial,
                    audioAmplitude = signals.amp,
                    isAudioOutputReactive = signals.outputReactive,
                    activeTurnId = turnController.currentTurnId(),
                    bargeInEnabled = lastAppliedVoiceSettings.interruptMikasaEnabled,
                    canResumeSpeech = ttsService.canResume.value || elevenLabsService.canResume.value,
                    isTtsAvailable = ttsService.isAvailable.value,
                    isSpeechRecognitionAvailable = speechService.isAvailable(),
                    availableVoices = ttsService.availableVoices.value,
                    wakeWordStatus = signals.wakeStatus,
                    wakeMicState = derivedWakeMicState,
                    isWakeWordActive = signals.wakeActive,
                    wakeWordDetailMessage = signals.wakeDetail,
                    geminiLiveStatus = signals.liveStatus,
                    geminiLiveDetail = signals.liveDetail,
                    isProcessing = derivedSession == VoiceSessionState.THINKING,
                    isBatteryOptimizationIgnored = wakeWordService.isBatteryOptimizationIgnored()
                )
                syncAcousticBargeInMonitor(
                    isTtsSpeakingNow = signals.speaking &&
                        signals.liveStatus != GeminiLiveStatus.SPEAKING &&
                        !signals.paused
                )
            }
        }

        scope.launch {
            val baseMeta = combine(
                ttsService.availableVoices,
                ttsService.activeVoiceName,
                ttsService.activeLocaleTag,
                ttsService.activeLanguageStatus
            ) { voices, voiceName, localeTag, langStatus ->
                TtsMetadataSnapshot(voices, voiceName, localeTag, langStatus)
            }
            val engineMeta = combine(
                ttsService.availableEngines,
                ttsService.activeEnginePackage,
                ttsService.activeEngineLabel
            ) { engines, enginePkg, engineLabel ->
                Triple(engines, enginePkg, engineLabel)
            }
            combine(baseMeta, engineMeta) { meta, eng ->
                meta to eng
            }.collect { (meta, eng) ->
                _runtimeState.value = _runtimeState.value.copy(
                    availableVoices = meta.voices,
                    availableEngines = eng.first,
                    activeEnginePackage = eng.second,
                    activeEngineLabel = eng.third,
                    isTtsAvailable = ttsService.isAvailable.value,
                    activeTtsVoiceName = meta.voiceName,
                    activeTtsLocaleTag = meta.localeTag,
                    activeTtsStatusMessage = meta.langStatus
                )
            }
        }
    }

    fun applyVoiceSettings(voiceSettings: VoiceSettings) {
        lastAppliedVoiceSettings = voiceSettings
        val effectiveLocale = LanguageDetector.resolveEffectiveLocaleTag(
            voiceLanguage = voiceSettings.language,
            preferredLanguageTag = voiceSettings.preferredLanguageTag
        )
        ttsService.setEngine(voiceSettings.selectedTtsEngine)
        ttsService.setVoiceProfile(voiceSettings.selectedVoiceProfile)
        ttsService.setLanguage(voiceSettings.language)
        ttsService.setLocaleTag(effectiveLocale)
        ttsService.setPronunciationNormalization(voiceSettings.speechNormalizerEnabled)
        speechService.setPreferredLocaleTag(effectiveLocale)
        ttsService.setRate(voiceSettings.speechSpeed)
        ttsService.setPitch(voiceSettings.pitch)
        ttsService.setVolume(voiceSettings.volume)
        ttsService.setVoice(voiceSettings.selectedVoiceId)
        elevenLabsService.setVolume(voiceSettings.volume)
        wakeWordService.setWakePhrase(voiceSettings.wakePhrase)
        wakeWordService.setSensitivityScore(voiceSettings.wakeWordSensitivity)
        _runtimeState.value = _runtimeState.value.copy(
            bargeInEnabled = voiceSettings.interruptMikasaEnabled
        )
        if (!isSpeaking.value && _runtimeState.value.sessionState != VoiceSessionState.PAUSED) {
            _runtimeState.value = _runtimeState.value.copy(
                activeProvider = voiceSettings.voiceProvider,
                selectedVoiceProfile = voiceSettings.selectedVoiceProfile
            )
        }
    }

    fun setOnBargeInListener(listener: (() -> Unit)?) {
        onBargeInDetected = listener
    }

    private fun syncAcousticBargeInMonitor(isTtsSpeakingNow: Boolean) {
        val canMonitor = isTtsSpeakingNow &&
            lastAppliedVoiceSettings.interruptMikasaEnabled &&
            onBargeInDetected != null &&
            !speechService.isListening.value
        if (canMonitor) {
            bargeInMonitor.startIfSupported {
                scope.launch {
                    onBargeInDetected?.invoke()
                }
            }
        } else {
            bargeInMonitor.stop()
        }
    }

    fun beginStreamingSpeech(
        voiceSettings: VoiceSettings,
        onFinished: (() -> Unit)? = null
    ): Long {
        if (!voiceSettings.voiceEnabled || !ttsService.isAvailable.value ||
            voiceSettings.voiceProvider == VoiceProviderType.ELEVENLABS
        ) {
            return 0L
        }
        stopSpeakingInternal(clearFallbackNotice = true)
        clearErrorState()
        applyVoiceSettings(voiceSettings)
        val turnId = turnController.beginTurn()
        _runtimeState.value = _runtimeState.value.copy(
            activeProvider = VoiceProviderType.SYSTEM,
            fallbackNotice = null,
            activeTurnId = turnId
        )
        wakeWordService.pauseForSpeaking()
        ttsService.beginStreamingTurn(turnId) {
            if (turnController.isTurnActive(turnId)) {
                turnController.cancelActiveTurn()
            }
            wakeWordService.resumeAfterSpeaking()
            onFinished?.invoke()
        }
        return turnId
    }

    fun enqueueStreamingSpeechChunk(turnId: Long, sentenceText: String) {
        if (turnId <= 0L || !turnController.isTurnActive(turnId)) return
        if (sentenceText.isBlank()) return
        if (_runtimeState.value.sessionState == VoiceSessionState.THINKING) {
            markThinking(false)
        }
        ttsService.enqueueStreamingSentence(turnId, sentenceText)
    }

    fun finishStreamingSpeech(turnId: Long) {
        if (turnId <= 0L || !turnController.isTurnActive(turnId)) return
        ttsService.finishStreamingTurn(turnId)
    }

    fun interruptCurrentTurn(): Boolean {
        val wasActive = isSpeaking.value ||
            _runtimeState.value.sessionState == VoiceSessionState.THINKING ||
            _runtimeState.value.sessionState == VoiceSessionState.PAUSED ||
            geminiLiveService.isActive()
        turnController.cancelActiveTurn()
        bargeInMonitor.stop()
        if (geminiLiveService.isActive()) {
            geminiLiveService.interruptCurrentOutput()
        }
        stopSpeakingInternal(clearFallbackNotice = false)
        _runtimeState.value = _runtimeState.value.copy(
            sessionState = VoiceSessionState.INTERRUPTED,
            audioAmplitude = 0f,
            isAudioOutputReactive = false,
            isProcessing = false
        )
        return wasActive
    }

    fun speak(
        text: String,
        voiceSettings: VoiceSettings,
        onFinished: (() -> Unit)? = null,
        elevenLabsApiKeyOverride: String? = null
    ) {
        if (!voiceSettings.voiceEnabled) {
            onFinished?.invoke()
            return
        }

        stopSpeakingInternal(clearFallbackNotice = true)
        clearErrorState()
        applyVoiceSettings(voiceSettings)
        val turnId = turnController.beginTurn()

        if (voiceSettings.voiceProvider == VoiceProviderType.ELEVENLABS) {
            _runtimeState.value = _runtimeState.value.copy(
                activeProvider = VoiceProviderType.ELEVENLABS,
                fallbackNotice = null,
                activeTurnId = turnId
            )
            wakeWordService.pauseForSpeaking()
            scope.launch {
                val apiKey = (elevenLabsApiKeyOverride ?: resolveElevenLabsKey()).trim()
                if (!turnController.isTurnActive(turnId)) return@launch
                elevenLabsService.speak(
                    rawText = text,
                    apiKey = apiKey,
                    voiceId = voiceSettings.elevenLabsVoiceId,
                    voiceSettings = voiceSettings,
                    onPlaybackStarted = {
                        _runtimeState.value = _runtimeState.value.copy(
                            activeProvider = VoiceProviderType.ELEVENLABS
                        )
                    },
                    onFinished = {
                        wakeWordService.resumeAfterSpeaking()
                        if (turnController.isTurnActive(turnId)) {
                            onFinished?.invoke()
                        }
                    },
                    onFallbackRequired = { err ->
                        if (!turnController.isTurnActive(turnId)) return@speak
                        val fallbackMsg = "ElevenLabs voice unavailable. Switching to system voice. (${err.userMessage})"
                        _runtimeState.value = _runtimeState.value.copy(
                            activeProvider = VoiceProviderType.SYSTEM,
                            fallbackNotice = fallbackMsg
                        )
                        speakViaSystemTts(
                            text = text,
                            voiceSettings = voiceSettings,
                            onFinished = onFinished,
                            preserveFallbackNotice = true,
                            turnId = turnId
                        )
                    }
                )
            }
        } else {
            speakViaSystemTts(
                text = text,
                voiceSettings = voiceSettings,
                onFinished = onFinished,
                preserveFallbackNotice = false,
                turnId = turnId
            )
        }
    }

    // Backward-compatible helper
    fun speak(
        rawText: String,
        language: VoiceLanguage,
        speechSpeed: Float,
        voiceEnabled: Boolean,
        onFinished: (() -> Unit)? = null
    ) {
        if (!voiceEnabled) {
            onFinished?.invoke()
            return
        }
        speakViaSystemTts(
            text = rawText,
            voiceSettings = VoiceSettings(
                voiceEnabled = true,
                voiceProvider = VoiceProviderType.SYSTEM,
                language = language,
                speechSpeed = speechSpeed
            ),
            onFinished = onFinished,
            preserveFallbackNotice = false
        )
    }

    private var lastTranscriptNormalized: String = ""
    private var lastTranscriptTimestamp: Long = 0L

    private fun speakViaSystemTts(
        text: String,
        voiceSettings: VoiceSettings,
        onFinished: (() -> Unit)?,
        preserveFallbackNotice: Boolean,
        turnId: Long = turnController.beginTurn()
    ) {
        _runtimeState.value = _runtimeState.value.copy(
            activeProvider = VoiceProviderType.SYSTEM,
            fallbackNotice = if (preserveFallbackNotice) _runtimeState.value.fallbackNotice else null,
            activeTurnId = turnId
        )
        if (!ttsService.isAvailable.value) {
            setErrorState("System voice output is not available on this device.")
            onFinished?.invoke()
            return
        }
        val effectiveLocale = LanguageDetector.resolveEffectiveLocaleTag(
            voiceLanguage = voiceSettings.language,
            preferredLanguageTag = voiceSettings.preferredLanguageTag
        )
        ttsService.setLanguage(voiceSettings.language)
        ttsService.setLocaleTag(effectiveLocale)
        ttsService.setPronunciationNormalization(voiceSettings.speechNormalizerEnabled)
        ttsService.setRate(voiceSettings.speechSpeed)
        ttsService.setPitch(voiceSettings.pitch)
        ttsService.setVolume(voiceSettings.volume)
        ttsService.setVoice(voiceSettings.selectedVoiceId)
        wakeWordService.pauseForSpeaking()
        ttsService.speak(text, onFinished = {
            wakeWordService.resumeAfterSpeaking()
            if (turnController.isTurnActive(turnId)) {
                onFinished?.invoke()
            }
        })
    }

    suspend fun testElevenLabsConnection(apiKey: String): ElevenLabsDiagnostics {
        return elevenLabsService.testConnection(apiKey)
    }

    suspend fun fetchElevenLabsVoices(apiKey: String): ElevenLabsDiagnostics {
        return elevenLabsService.fetchAvailableVoices(apiKey)
    }

    fun refreshElevenLabsKeyPresence(hasKey: Boolean) {
        elevenLabsService.refreshKeyPresenceOnly(hasKey)
        if (!hasKey) {
            clearFallbackNotice()
            clearErrorState()
        }
    }

    fun previewElevenLabsVoice(
        voiceId: String,
        voiceSettings: VoiceSettings,
        apiKeyOverride: String? = null
    ) {
        val updatedSettings = voiceSettings.copy(
            voiceEnabled = true,
            voiceProvider = VoiceProviderType.ELEVENLABS,
            elevenLabsVoiceId = voiceId.trim()
        )
        runTestMikasaVoice(
            sentence = ElevenLabsTTSService.PREVIEW_SAMPLE_TEXT,
            voiceSettings = updatedSettings,
            apiKeyOverride = apiKeyOverride
        )
    }

    fun runTestMikasaVoice(
        sentence: String,
        voiceSettings: VoiceSettings,
        apiKeyOverride: String? = null
    ) {
        val textToSpeak = sentence.trim().ifBlank { ElevenLabsTTSService.PREVIEW_SAMPLE_TEXT }
        stopSpeakingInternal(clearFallbackNotice = true)
        clearErrorState()
        applyVoiceSettings(voiceSettings)

        _runtimeState.value = _runtimeState.value.copy(
            testVoiceStatus = TestVoiceStatus.GENERATING,
            testVoiceMessage = "Generating Mikasa voice…"
        )

        if (voiceSettings.voiceProvider == VoiceProviderType.ELEVENLABS) {
            scope.launch {
                val apiKey = (apiKeyOverride ?: resolveElevenLabsKey()).trim()
                elevenLabsService.speak(
                    rawText = textToSpeak,
                    apiKey = apiKey,
                    voiceId = voiceSettings.elevenLabsVoiceId,
                    voiceSettings = voiceSettings,
                    onPlaybackStarted = {
                        _runtimeState.value = _runtimeState.value.copy(
                            activeProvider = VoiceProviderType.ELEVENLABS,
                            testVoiceStatus = TestVoiceStatus.PLAYING,
                            testVoiceMessage = "Playing ElevenLabs audio…"
                        )
                    },
                    onFinished = {
                        _runtimeState.value = _runtimeState.value.copy(
                            testVoiceStatus = TestVoiceStatus.COMPLETED,
                            testVoiceMessage = "Completed"
                        )
                    },
                    onFallbackRequired = { err ->
                        val notice = "ElevenLabs voice unavailable. Switching to system voice. (${err.userMessage})"
                        if (ttsService.isAvailable.value) {
                            _runtimeState.value = _runtimeState.value.copy(
                                activeProvider = VoiceProviderType.SYSTEM,
                                fallbackNotice = notice,
                                testVoiceStatus = TestVoiceStatus.PLAYING,
                                testVoiceMessage = "Switched to System Voice (ElevenLabs skipped)"
                            )
                            speakViaSystemTts(
                                text = textToSpeak,
                                voiceSettings = voiceSettings,
                                onFinished = {
                                    _runtimeState.value = _runtimeState.value.copy(
                                        testVoiceStatus = TestVoiceStatus.COMPLETED,
                                        testVoiceMessage = "Completed via System Voice"
                                    )
                                },
                                preserveFallbackNotice = true
                            )
                        } else {
                            _runtimeState.value = _runtimeState.value.copy(
                                activeProvider = VoiceProviderType.SYSTEM,
                                fallbackNotice = notice,
                                testVoiceStatus = TestVoiceStatus.ERROR,
                                testVoiceMessage = err.userMessage
                            )
                        }
                    }
                )
            }
        } else {
            if (!ttsService.isAvailable.value) {
                _runtimeState.value = _runtimeState.value.copy(
                    activeProvider = VoiceProviderType.SYSTEM,
                    testVoiceStatus = TestVoiceStatus.ERROR,
                    testVoiceMessage = "System voice output is unavailable on this device."
                )
                return
            }
            _runtimeState.value = _runtimeState.value.copy(
                activeProvider = VoiceProviderType.SYSTEM,
                testVoiceStatus = TestVoiceStatus.PLAYING,
                testVoiceMessage = "Playing System voice (${_runtimeState.value.activeTtsVoiceName})…"
            )
            speakViaSystemTts(
                text = textToSpeak,
                voiceSettings = voiceSettings,
                onFinished = {
                    _runtimeState.value = _runtimeState.value.copy(
                        testVoiceStatus = TestVoiceStatus.COMPLETED,
                        testVoiceMessage = "Completed"
                    )
                },
                preserveFallbackNotice = false
            )
        }
    }

    fun clearFallbackNotice() {
        _runtimeState.value = _runtimeState.value.copy(fallbackNotice = null)
    }

    fun recordGeminiResponseReceived() {
        elevenLabsService.recordPipelineEvent("Gemini response received")
    }

    fun stopSpeaking() {
        stopSpeakingInternal(clearFallbackNotice = false)
        if (_runtimeState.value.testVoiceStatus == TestVoiceStatus.PLAYING ||
            _runtimeState.value.testVoiceStatus == TestVoiceStatus.GENERATING
        ) {
            _runtimeState.value = _runtimeState.value.copy(
                testVoiceStatus = TestVoiceStatus.IDLE,
                testVoiceMessage = "Speech stopped."
            )
        }
    }

    private fun stopSpeakingInternal(clearFallbackNotice: Boolean) {
        turnController.cancelActiveTurn()
        bargeInMonitor.stop()
        elevenLabsService.stop()
        ttsService.stop()
        wakeWordService.resumeAfterSpeaking()
        if (clearFallbackNotice) {
            _runtimeState.value = _runtimeState.value.copy(fallbackNotice = null)
        }
    }

    fun pauseSpeaking() {
        if (elevenLabsService.isSpeaking.value) {
            elevenLabsService.pause()
        }
        if (ttsService.isSpeaking.value) {
            ttsService.pause()
        }
    }

    fun resumeSpeaking() {
        if (elevenLabsService.isPaused.value) {
            elevenLabsService.resume()
        }
        if (ttsService.isPaused.value) {
            ttsService.resume()
        }
    }

    fun setVoice(voiceId: String) = ttsService.setVoice(voiceId)
    fun setLanguage(language: VoiceLanguage) = ttsService.setLanguage(language)
    fun setRate(rate: Float) = ttsService.setRate(rate)
    fun setPitch(pitch: Float) = ttsService.setPitch(pitch)
    fun setVolume(volume: Float) {
        ttsService.setVolume(volume)
        elevenLabsService.setVolume(volume)
    }

    fun startListening(
        language: VoiceLanguage,
        onTranscript: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        if (isSpeaking.value || _runtimeState.value.sessionState == VoiceSessionState.PAUSED) {
            stopSpeaking()
        }
        clearErrorState()
        wakeWordService.pauseForCommandTurn()
        speechService.startListening(
            language = language,
            onResult = { transcript ->
                val now = System.currentTimeMillis()
                val normalized = transcript.trim().lowercase()
                val elapsed = now - lastTranscriptTimestamp
                if (shouldIgnoreDuplicateTranscript(lastTranscriptNormalized, normalized, elapsed)) {
                    clearErrorState()
                    wakeWordService.resumeAfterCommandTurn()
                    return@startListening
                }
                lastTranscriptNormalized = normalized
                lastTranscriptTimestamp = now
                clearErrorState()
                onTranscript(transcript)
            },
            onError = { message ->
                setErrorState(message)
                wakeWordService.resumeAfterCommandTurn()
                onError(message)
            }
        )
    }

    fun stopListening() {
        speechService.stopListening()
    }

    fun cancelListening() {
        speechService.cancel()
        wakeWordService.resumeAfterCommandTurn()
        if (_runtimeState.value.sessionState == VoiceSessionState.INTERRUPTED) {
            _runtimeState.value = _runtimeState.value.copy(sessionState = VoiceSessionState.IDLE)
        }
    }

    fun markThinking(thinking: Boolean) {
        val current = _runtimeState.value
        val next = when {
            thinking -> VoiceSessionState.THINKING
            speechService.isListening.value -> VoiceSessionState.LISTENING
            isSpeaking.value -> VoiceSessionState.SPEAKING
            else -> VoiceSessionState.IDLE
        }
        _runtimeState.value = current.copy(
            sessionState = next,
            isProcessing = thinking
        )
    }

    fun setErrorState(message: String) {
        _runtimeState.value = _runtimeState.value.copy(
            sessionState = VoiceSessionState.ERROR,
            errorMessage = message,
            isProcessing = false
        )
    }

    fun clearErrorState() {
        val current = _runtimeState.value
        if (current.sessionState == VoiceSessionState.ERROR || current.errorMessage != null) {
            _runtimeState.value = current.copy(
                sessionState = VoiceSessionState.IDLE,
                errorMessage = null
            )
        }
    }

    fun refreshMicPermission(wasDeniedByUser: Boolean = false): MicPermissionState {
        if (wasDeniedByUser) micDeniedOnce = true
        val state = computeMicPermissionState(micDeniedOnce)
        val wakeStatus = wakeWordService.refreshEnvironmentStatus()
        _runtimeState.value = _runtimeState.value.copy(
            micPermission = state,
            isSpeechRecognitionAvailable = speechService.isAvailable(),
            isTtsAvailable = ttsService.isAvailable.value,
            wakeWordStatus = wakeStatus,
            isBatteryOptimizationIgnored = wakeWordService.isBatteryOptimizationIgnored()
        )
        return state
    }

    fun testVoice(voiceSettings: VoiceSettings) {
        val sample = when (voiceSettings.language) {
            VoiceLanguage.HINDI -> "Namaste! Main Mikasa hoon, aapki personal AI assistant."
            VoiceLanguage.ENGLISH -> "Hi! I am Mikasa, your personal AI assistant. Ready whenever you are."
            VoiceLanguage.OTHER -> {
                val profile = LanguageDetector.findProfileByTag(voiceSettings.preferredLanguageTag)
                "Hi Avinash! Main Mikasa hoon. Selected language: ${profile?.displayName ?: voiceSettings.preferredLanguageTag}."
            }
            VoiceLanguage.AUTO, VoiceLanguage.HINGLISH -> ElevenLabsTTSService.PREVIEW_SAMPLE_TEXT
        }
        runTestMikasaVoice(sample, voiceSettings)
    }

    fun previewVoiceProfile(profile: MikasaVoiceProfile, voiceSettings: VoiceSettings) {
        val sample = when (profile) {
            MikasaVoiceProfile.SOFT_GIRLFRIEND -> "Hey Avinash, main Mikasa hoon. Batao aaj hum kya karein?"
            MikasaVoiceProfile.WARM_MATURE -> "Hello Avinash, I am right here with you. Take a breath and tell me what you need."
            MikasaVoiceProfile.CUTE_ENERGETIC -> "Hi Avinash! Ready to get things done today? Let's make it awesome!"
            MikasaVoiceProfile.SMOOTH_ELEGANT -> "Good to see you, Avinash. Everything is ready whenever you want to begin."
            MikasaVoiceProfile.NATURAL_ANIME -> "Avinash! Main hamesha tumhari help ke liye ready hoon, chalo start karte hain!"
        }
        val tunedSettings = voiceSettings.copy(
            voiceEnabled = true,
            voiceProvider = VoiceProviderType.SYSTEM,
            selectedVoiceProfile = profile,
            pitch = profile.pitch,
            speechSpeed = profile.rate
        )
        runTestMikasaVoice(sample, tunedSettings)
    }

    fun startGeminiLive(
        apiKey: String,
        voiceProfile: MikasaVoiceProfile,
        systemInstruction: String,
        onTranscriptPair: ((userText: String, assistantText: String) -> Unit)? = null,
        onFallbackRequired: (String) -> Unit = {}
    ) {
        stopSpeaking()
        cancelListening()
        wakeWordService.pauseForCommandTurn()
        geminiLiveService.startSession(
            apiKey = apiKey,
            voiceProfile = voiceProfile,
            systemInstruction = systemInstruction,
            onTranscriptPair = onTranscriptPair,
            onFallbackRequired = { reason ->
                wakeWordService.resumeAfterCommandTurn()
                onFallbackRequired(reason)
            }
        )
    }

    fun stopGeminiLive() {
        geminiLiveService.stopSession()
        wakeWordService.resumeAfterCommandTurn()
    }

    fun startWakeWordListening(voiceSettings: VoiceSettings): Boolean {
        applyVoiceSettings(voiceSettings)
        val started = wakeWordService.startListening()
        _runtimeState.value = _runtimeState.value.copy(
            wakeWordStatus = wakeWordService.status.value,
            isWakeWordActive = wakeWordService.isListeningActive.value,
            wakeWordDetailMessage = wakeWordService.detailMessage.value
        )
        return started
    }

    fun stopWakeWordListening() {
        wakeWordService.stopListening()
        _runtimeState.value = _runtimeState.value.copy(
            wakeWordStatus = wakeWordService.status.value,
            isWakeWordActive = false,
            wakeWordDetailMessage = wakeWordService.detailMessage.value
        )
    }

    fun resumeWakeWordAfterTurn() {
        wakeWordService.resumeAfterCommandTurn()
    }

    fun reportWakeMicState(state: com.example.types.WakeMicState) {
        wakeWordService.reportMicState(state)
        _runtimeState.value = _runtimeState.value.copy(wakeMicState = state)
    }

    fun testWakeWord(): String {
        val result = wakeWordService.testWakeWord()
        _runtimeState.value = _runtimeState.value.copy(
            wakeWordStatus = wakeWordService.status.value,
            wakeWordDetailMessage = wakeWordService.detailMessage.value
        )
        return result
    }

    fun requestWakeWordSetup(): String {
        val info = wakeWordService.requestSetupInfo()
        _runtimeState.value = _runtimeState.value.copy(
            wakeWordStatus = wakeWordService.status.value,
            wakeWordDetailMessage = info
        )
        return info
    }

    fun isSpeechRecognitionAvailable(): Boolean = speechService.isAvailable()

    fun createSpeechRecognizerIntent(language: VoiceLanguage): Intent {
        return speechService.createFallbackRecognizerIntent(language)
    }

    fun release() {
        turnController.cancelActiveTurn()
        bargeInMonitor.stop()
        geminiLiveService.release()
        speechService.release()
        ttsService.release()
        elevenLabsService.release()
        wakeWordService.stopListening()
    }

    private fun computeMicPermissionState(wasDeniedOnce: Boolean): MicPermissionState {
        if (!speechService.isAvailable() &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED
        ) {
            return if (wasDeniedOnce) MicPermissionState.DENIED else MicPermissionState.UNAVAILABLE
        }
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        return when {
            granted -> MicPermissionState.GRANTED
            wasDeniedOnce -> MicPermissionState.DENIED
            else -> MicPermissionState.PROMPT
        }
    }

    private data class OutputVoiceSignals(
        val speaking: Boolean,
        val paused: Boolean,
        val ttsAmplitude: Float
    )

    private data class TtsMetadataSnapshot(
        val voices: List<SystemVoiceProfile>,
        val voiceName: String,
        val localeTag: String,
        val langStatus: String
    )

    private data class LiveVoiceSnapshot(
        val status: GeminiLiveStatus,
        val detail: String,
        val amplitude: Float,
        val inputTranscript: String
    )

    private data class WakeVoiceSnapshot(
        val status: com.example.types.WakeWordStatus,
        val active: Boolean,
        val detail: String,
        val micState: com.example.types.WakeMicState
    )

    private data class CombinedVoiceSignals(
        val listening: Boolean,
        val partial: String,
        val amp: Float,
        val outputReactive: Boolean,
        val speaking: Boolean,
        val paused: Boolean,
        val wakeStatus: com.example.types.WakeWordStatus,
        val wakeActive: Boolean,
        val wakeDetail: String,
        val wakeMicState: com.example.types.WakeMicState,
        val liveStatus: GeminiLiveStatus,
        val liveDetail: String
    )

    companion object {
        const val DUPLICATE_TRANSCRIPT_WINDOW_MS = 1800L

        fun shouldIgnoreDuplicateTranscript(
            previousNormalized: String,
            currentNormalized: String,
            elapsedMs: Long,
            windowMs: Long = DUPLICATE_TRANSCRIPT_WINDOW_MS
        ): Boolean {
            if (currentNormalized.isBlank() || previousNormalized.isBlank()) return false
            return previousNormalized == currentNormalized && elapsedMs in 0..windowMs
        }
    }
}
