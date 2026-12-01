package com.example.services

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.example.types.MikasaVoiceProfile
import com.example.types.SystemVoiceProfile
import com.example.types.TtsEngineProfile
import com.example.types.VoiceLanguage
import com.example.utils.EmotionalProsodyAnalyzer
import com.example.utils.LanguageDetector
import com.example.utils.SpeechTextNormalizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

/**
 * Modular Text-To-Speech contract. Primary on-device System Voice engine
 * supports Hindi, English, and Hinglish with engine switching, automatic fallback,
 * streaming sentence queue, turn-token cancellation, real word cadence amplitude, and audio focus.
 */
interface TextToSpeechService {
    val isSpeaking: StateFlow<Boolean>
    val isPaused: StateFlow<Boolean>
    val isAvailable: StateFlow<Boolean>
    val canResume: StateFlow<Boolean>
    val audioAmplitude: StateFlow<Float>
        get() = MutableStateFlow(0f)
    val availableVoices: StateFlow<List<SystemVoiceProfile>>
    val availableEngines: StateFlow<List<TtsEngineProfile>>
        get() = MutableStateFlow(emptyList())
    val activeEnginePackage: StateFlow<String>
        get() = MutableStateFlow("")
    val activeEngineLabel: StateFlow<String>
        get() = MutableStateFlow("System Default Engine")
    val activeVoiceName: StateFlow<String>
        get() = MutableStateFlow("System Default")
    val activeLocaleTag: StateFlow<String>
        get() = MutableStateFlow("en-IN")
    val activeLanguageStatus: StateFlow<String>
        get() = MutableStateFlow("System Voice Ready")

    fun speak(text: String, onFinished: (() -> Unit)? = null)
    fun beginStreamingTurn(turnId: Long, onFinished: (() -> Unit)? = null) {}
    fun enqueueStreamingSentence(turnId: Long, rawSentence: String) {}
    fun finishStreamingTurn(turnId: Long) {}
    fun stop()
    fun pause()
    fun resume()
    fun setVoice(voiceId: String)
    fun setEngine(enginePackage: String) {}
    fun setVoiceProfile(profile: MikasaVoiceProfile) {}
    fun setLanguage(language: VoiceLanguage)
    fun setLocaleTag(localeTag: String) {}
    fun setPronunciationNormalization(enabled: Boolean) {}
    fun setRate(rate: Float)
    fun setPitch(pitch: Float)
    fun setVolume(volume: Float)
    fun refreshVoices()
    fun refreshEngines() {}
    fun release()
}

class AndroidTextToSpeechService(
    context: Context
) : TextToSpeechService, TextToSpeech.OnInitListener {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var hasAudioFocus = false
    private var audioFocusRequest: AudioFocusRequest? = null

    private val _isSpeaking = MutableStateFlow(false)
    override val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _isPaused = MutableStateFlow(false)
    override val isPaused: StateFlow<Boolean> = _isPaused.asStateFlow()

    private val _isAvailable = MutableStateFlow(false)
    override val isAvailable: StateFlow<Boolean> = _isAvailable.asStateFlow()

    private val _canResume = MutableStateFlow(false)
    override val canResume: StateFlow<Boolean> = _canResume.asStateFlow()

    private val _audioAmplitude = MutableStateFlow(0f)
    override val audioAmplitude: StateFlow<Float> = _audioAmplitude.asStateFlow()

    private val _availableVoices = MutableStateFlow<List<SystemVoiceProfile>>(emptyList())
    override val availableVoices: StateFlow<List<SystemVoiceProfile>> = _availableVoices.asStateFlow()

    private val _availableEngines = MutableStateFlow<List<TtsEngineProfile>>(emptyList())
    override val availableEngines: StateFlow<List<TtsEngineProfile>> = _availableEngines.asStateFlow()

    private val _activeEnginePackage = MutableStateFlow("")
    override val activeEnginePackage: StateFlow<String> = _activeEnginePackage.asStateFlow()

    private val _activeEngineLabel = MutableStateFlow("System Default Engine")
    override val activeEngineLabel: StateFlow<String> = _activeEngineLabel.asStateFlow()

    private val _activeVoiceName = MutableStateFlow("System Default")
    override val activeVoiceName: StateFlow<String> = _activeVoiceName.asStateFlow()

    private val _activeLocaleTag = MutableStateFlow("en-IN")
    override val activeLocaleTag: StateFlow<String> = _activeLocaleTag.asStateFlow()

    private val _activeLanguageStatus = MutableStateFlow("Initializing Android TTS…")
    override val activeLanguageStatus: StateFlow<String> = _activeLanguageStatus.asStateFlow()

    private var requestedEnginePackage: String = ""
    private var autoPreferredGoogleEngine: Boolean = false
    private var isFallbackInitAttempt: Boolean = false
    private var currentVoiceProfile: MikasaVoiceProfile = MikasaVoiceProfile.SOFT_GIRLFRIEND
    private var currentLanguage: VoiceLanguage = VoiceLanguage.AUTO
    private var currentLocaleTag: String = VoiceLanguage.AUTO.localeTag
    private var pronunciationNormalizationEnabled: Boolean = true
    private var currentVoiceId: String = ""
    private var currentRate: Float = 1.0f
    private var currentPitch: Float = MikasaVoiceProfile.SOFT_GIRLFRIEND.pitch
    private var currentVolume: Float = 1.0f
    private var lastAppliedLocaleTag: String = ""
    private var lastAppliedVoiceName: String = ""

    private val queueLock = Any()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val sentenceQueue = mutableListOf<String>()
    private var currentSentenceIndex: Int = 0
    private var activeCompletionCallback: (() -> Unit)? = null
    private var currentUtteranceId: String? = null
    private var activeTurnId: Long = 0L
    private var streamingTurnOpen: Boolean = false
    private var isUtteranceInFlight: Boolean = false
    private val ampDecayRunnable = Runnable {
        if (_isSpeaking.value && !_isPaused.value) {
            _audioAmplitude.value = (0.16f * currentVolume).coerceIn(0.05f, 0.25f)
        } else {
            _audioAmplitude.value = 0f
        }
    }

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                if (_isSpeaking.value) {
                    pause()
                }
            }
            AudioManager.AUDIOFOCUS_GAIN -> Unit
        }
    }

    init {
        initTtsEngine(enginePackage = "", isFallback = false)
    }

    private fun initTtsEngine(enginePackage: String, isFallback: Boolean) {
        stopInternal(clearQueue = true)
        runCatching { tts?.shutdown() }
        tts = null
        ttsReady = false
        lastAppliedLocaleTag = ""
        lastAppliedVoiceName = ""
        requestedEnginePackage = enginePackage.trim()
        isFallbackInitAttempt = isFallback

        val targetInitPackage = when {
            requestedEnginePackage.isNotBlank() -> {
                autoPreferredGoogleEngine = false
                requestedEnginePackage
            }
            !isFallback && isPackageInstalled(GOOGLE_TTS_PACKAGE) -> {
                autoPreferredGoogleEngine = true
                GOOGLE_TTS_PACKAGE
            }
            else -> {
                autoPreferredGoogleEngine = false
                ""
            }
        }

        runCatching {
            tts = if (targetInitPackage.isNotBlank()) {
                TextToSpeech(appContext, this, targetInitPackage)
            } else {
                TextToSpeech(appContext, this)
            }
        }.onFailure {
            if ((requestedEnginePackage.isNotBlank() || autoPreferredGoogleEngine) && !isFallback) {
                initTtsEngine(enginePackage = "", isFallback = true)
            } else {
                _isAvailable.value = false
                _activeLanguageStatus.value = "System TTS unavailable on this device"
            }
        }
    }

    private fun isPackageInstalled(pkg: String): Boolean {
        return runCatching {
            appContext.packageManager.getPackageInfo(pkg, 0)
            true
        }.getOrDefault(false)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            ttsReady = true
            _isAvailable.value = true
            runCatching {
                tts?.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
            }
            setupProgressListener()
            refreshEngines()
            refreshVoices()
            applyEngineParameters(effectiveLocaleTag())
            if (isFallbackInitAttempt) {
                _activeLanguageStatus.value = "Using automatic System Default fallback voice"
            }
        } else {
            if ((requestedEnginePackage.isNotBlank() || autoPreferredGoogleEngine) && !isFallbackInitAttempt) {
                _activeLanguageStatus.value = "Engine unavailable; switching to System Default fallback…"
                initTtsEngine(enginePackage = "", isFallback = true)
            } else {
                ttsReady = false
                _isAvailable.value = false
                _activeLanguageStatus.value = "Android TTS initialization failed"
            }
        }
    }

    private fun setupProgressListener() {
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                synchronized(queueLock) {
                    if (utteranceId == currentUtteranceId) {
                        isUtteranceInFlight = true
                        _isSpeaking.value = true
                        _isPaused.value = false
                        _audioAmplitude.value = (0.48f * currentVolume).coerceIn(0.18f, 0.85f)
                    }
                }
            }

            override fun onRangeStart(utteranceId: String?, start: Int, end: Int, frame: Int) {
                val matched = synchronized(queueLock) { utteranceId == currentUtteranceId && !_isPaused.value }
                if (!matched) return
                val spanLen = (end - start).coerceIn(1, 14)
                val cadence = (0.34f + (spanLen / 14f) * 0.56f) * currentVolume.coerceIn(0.25f, 1f)
                _audioAmplitude.value = cadence.coerceIn(0.22f, 0.94f)
                mainHandler.removeCallbacks(ampDecayRunnable)
                mainHandler.postDelayed(ampDecayRunnable, 130L)
            }

            override fun onDone(utteranceId: String?) {
                var nextSentenceReady = false
                var shouldFinishTurn = false
                var pauseMs = 95L
                val expectedTurn: Long
                synchronized(queueLock) {
                    if (utteranceId != currentUtteranceId) return
                    isUtteranceInFlight = false
                    expectedTurn = activeTurnId
                    val completedText = sentenceQueue.getOrNull(currentSentenceIndex).orEmpty()
                    pauseMs = EmotionalProsodyAnalyzer.analyze(
                        sentence = completedText,
                        basePitch = currentPitch,
                        baseRate = currentRate
                    ).pauseAfterMs
                    val nextIndex = currentSentenceIndex + 1
                    if (!_isPaused.value && nextIndex < sentenceQueue.size) {
                        currentSentenceIndex = nextIndex
                        nextSentenceReady = true
                    } else if (!_isPaused.value && !streamingTurnOpen) {
                        shouldFinishTurn = true
                    } else {
                        // Stream still open waiting for next chunk
                        _audioAmplitude.value = 0.08f
                    }
                }
                mainHandler.removeCallbacks(ampDecayRunnable)
                if (nextSentenceReady) {
                    mainHandler.postDelayed({
                        val stillValid = synchronized(queueLock) {
                            activeTurnId == expectedTurn && !_isPaused.value
                        }
                        if (stillValid) {
                            speakCurrentSentence()
                        }
                    }, pauseMs)
                } else if (shouldFinishTurn) {
                    finishPlaybackAndNotify()
                }
            }

            override fun onStop(utteranceId: String?, interrupted: Boolean) {
                val matches = synchronized(queueLock) { utteranceId == currentUtteranceId }
                if (matches) {
                    synchronized(queueLock) {
                        isUtteranceInFlight = false
                        if (!_isPaused.value) {
                            _isSpeaking.value = false
                        }
                        _audioAmplitude.value = 0f
                    }
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                val matches = synchronized(queueLock) { utteranceId == currentUtteranceId }
                if (matches) {
                    handleUtteranceError()
                }
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                val matches = synchronized(queueLock) { utteranceId == currentUtteranceId }
                if (matches) {
                    handleUtteranceError()
                }
            }
        })
    }

    private fun finishPlaybackAndNotify() {
        mainHandler.removeCallbacks(ampDecayRunnable)
        val callback = synchronized(queueLock) {
            isUtteranceInFlight = false
            streamingTurnOpen = false
            _isSpeaking.value = false
            _canResume.value = false
            _audioAmplitude.value = 0f
            sentenceQueue.clear()
            currentSentenceIndex = 0
            currentUtteranceId = null
            abandonAudioFocus()
            val cb = activeCompletionCallback
            activeCompletionCallback = null
            cb
        }
        if (callback != null) {
            mainHandler.post { callback.invoke() }
        }
    }

    private fun handleUtteranceError() {
        mainHandler.removeCallbacks(ampDecayRunnable)
        val callback = synchronized(queueLock) {
            isUtteranceInFlight = false
            streamingTurnOpen = false
            _isSpeaking.value = false
            _isPaused.value = false
            _canResume.value = false
            _audioAmplitude.value = 0f
            sentenceQueue.clear()
            currentSentenceIndex = 0
            currentUtteranceId = null
            abandonAudioFocus()
            val cb = activeCompletionCallback
            activeCompletionCallback = null
            cb
        }
        if (callback != null) {
            mainHandler.post { callback.invoke() }
        }
    }

    override fun speak(text: String, onFinished: (() -> Unit)?) {
        if (!ttsReady) {
            _isSpeaking.value = false
            _audioAmplitude.value = 0f
            _activeLanguageStatus.value = "System TTS is not ready"
            onFinished?.invoke()
            return
        }

        val cleaned = SpeechTextNormalizer.normalizeForSpeech(
            rawText = text,
            applyPronunciationAndPauseRules = pronunciationNormalizationEnabled
        )
        if (cleaned.isBlank()) {
            onFinished?.invoke()
            return
        }

        val sentences = SpeechTextNormalizer.splitIntoSpeakableSentences(cleaned)
        synchronized(queueLock) {
            // Stop any active speech immediately to prevent overlapping audio
            activeCompletionCallback = null
            stopInternalLocked(clearQueue = true)

            activeTurnId += 1L
            streamingTurnOpen = false
            sentenceQueue.addAll(sentences)
            currentSentenceIndex = 0
            activeCompletionCallback = onFinished
            _isPaused.value = false
            _canResume.value = false
        }

        requestTransientAudioFocus()
        speakCurrentSentence()
    }

    override fun beginStreamingTurn(turnId: Long, onFinished: (() -> Unit)?) {
        if (!ttsReady) {
            _isSpeaking.value = false
            _audioAmplitude.value = 0f
            onFinished?.invoke()
            return
        }
        synchronized(queueLock) {
            activeCompletionCallback = null
            stopInternalLocked(clearQueue = true)
            activeTurnId = turnId
            streamingTurnOpen = true
            activeCompletionCallback = onFinished
            _isPaused.value = false
            _canResume.value = false
        }
        requestTransientAudioFocus()
    }

    override fun enqueueStreamingSentence(turnId: Long, rawSentence: String) {
        if (!ttsReady) return
        val cleaned = SpeechTextNormalizer.normalizeForSpeech(
            rawText = rawSentence,
            applyPronunciationAndPauseRules = pronunciationNormalizationEnabled
        )
        if (cleaned.isBlank()) return
        val parts = SpeechTextNormalizer.splitIntoSpeakableSentences(cleaned)
        if (parts.isEmpty()) return

        val shouldStartNow: Boolean
        synchronized(queueLock) {
            if (activeTurnId != turnId || !streamingTurnOpen) return
            val wasIdleAtEnd = !isUtteranceInFlight && currentSentenceIndex >= sentenceQueue.size && !_isPaused.value
            sentenceQueue.addAll(parts)
            shouldStartNow = wasIdleAtEnd && currentSentenceIndex < sentenceQueue.size
        }
        if (shouldStartNow) {
            mainHandler.post { speakCurrentSentence() }
        }
    }

    override fun finishStreamingTurn(turnId: Long) {
        val shouldCompleteNow = synchronized(queueLock) {
            if (activeTurnId != turnId) return
            streamingTurnOpen = false
            !isUtteranceInFlight && !_isPaused.value && currentSentenceIndex >= sentenceQueue.size
        }
        if (shouldCompleteNow) {
            finishPlaybackAndNotify()
        }
    }

    private fun speakCurrentSentence() {
        val engine: TextToSpeech?
        val sentence: String
        val utteranceId: String
        synchronized(queueLock) {
            engine = tts
            if (engine == null || !ttsReady || currentSentenceIndex >= sentenceQueue.size) {
                sentence = ""
                utteranceId = ""
            } else {
                sentence = sentenceQueue[currentSentenceIndex]
                utteranceId = UUID.randomUUID().toString()
                currentUtteranceId = utteranceId
                isUtteranceInFlight = true
            }
        }
        if (engine == null || sentence.isEmpty()) {
            val streamStillOpen = synchronized(queueLock) { streamingTurnOpen }
            if (!streamStillOpen) {
                finishPlaybackAndNotify()
            }
            return
        }

        val sentenceTargetLocale = resolveLocaleForSentence(sentence)
        val prosody = EmotionalProsodyAnalyzer.analyze(
            sentence = sentence,
            basePitch = currentPitch,
            baseRate = currentRate
        )
        applyEngineParameters(
            targetLocaleTag = sentenceTargetLocale,
            rateOverride = prosody.effectiveRate,
            pitchOverride = prosody.effectivePitch
        )

        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, currentVolume.coerceIn(0f, 1f))
        }
        _isSpeaking.value = true
        _audioAmplitude.value = (0.42f * currentVolume).coerceIn(0.15f, 0.8f)
        val enqueueStatus = runCatching {
            engine.speak(sentence, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
        }.getOrDefault(TextToSpeech.ERROR)

        if (enqueueStatus == TextToSpeech.ERROR) {
            handleUtteranceError()
        }
    }

    internal fun resolveLocaleForSentence(sentence: String): String {
        return if (currentLanguage == VoiceLanguage.AUTO || currentLanguage == VoiceLanguage.HINGLISH) {
            LanguageDetector.detect(
                text = sentence,
                preferredSetting = currentLanguage,
                preferredLanguageTag = currentLocaleTag
            ).localeTag
        } else {
            effectiveLocaleTag()
        }
    }

    override fun stop() {
        mainHandler.removeCallbacksAndMessages(null)
        synchronized(queueLock) {
            activeTurnId += 1L
            streamingTurnOpen = false
            activeCompletionCallback = null
            stopInternalLocked(clearQueue = true)
        }
    }

    override fun pause() {
        mainHandler.removeCallbacks(ampDecayRunnable)
        synchronized(queueLock) {
            if (!_isSpeaking.value || sentenceQueue.isEmpty()) return
            isUtteranceInFlight = false
            _isPaused.value = true
            _isSpeaking.value = false
            _audioAmplitude.value = 0f
            _canResume.value = currentSentenceIndex < sentenceQueue.size
            currentUtteranceId = null
            runCatching { tts?.stop() }
            abandonAudioFocus()
        }
    }

    override fun resume() {
        val shouldSpeak = synchronized(queueLock) {
            if (!ttsReady || !_isPaused.value || sentenceQueue.isEmpty()) {
                false
            } else {
                _isPaused.value = false
                _canResume.value = false
                currentSentenceIndex < sentenceQueue.size
            }
        }
        if (shouldSpeak) {
            requestTransientAudioFocus()
            speakCurrentSentence()
        }
    }

    override fun setVoice(voiceId: String) {
        currentVoiceId = voiceId.trim()
        if (ttsReady) {
            applyEngineParameters(effectiveLocaleTag())
        }
    }

    override fun setEngine(enginePackage: String) {
        val normalized = enginePackage.trim()
        if (normalized == requestedEnginePackage && ttsReady) return
        initTtsEngine(enginePackage = normalized, isFallback = false)
    }

    override fun setVoiceProfile(profile: MikasaVoiceProfile) {
        currentVoiceProfile = profile
        if (ttsReady) {
            applyEngineParameters(effectiveLocaleTag())
        }
    }

    override fun setLanguage(language: VoiceLanguage) {
        currentLanguage = language
        if (language != VoiceLanguage.OTHER) {
            currentLocaleTag = language.localeTag
        }
        if (ttsReady) {
            applyEngineParameters(effectiveLocaleTag())
        }
    }

    override fun setLocaleTag(localeTag: String) {
        if (localeTag.isNotBlank()) {
            currentLocaleTag = localeTag.trim()
            if (ttsReady) {
                applyEngineParameters(effectiveLocaleTag())
            }
        }
    }

    override fun setPronunciationNormalization(enabled: Boolean) {
        pronunciationNormalizationEnabled = enabled
    }

    override fun setRate(rate: Float) {
        currentRate = rate.coerceIn(0.6f, 1.6f)
        if (ttsReady) {
            tts?.setSpeechRate(currentRate)
        }
    }

    override fun setPitch(pitch: Float) {
        currentPitch = pitch.coerceIn(0.6f, 1.5f)
        if (ttsReady) {
            tts?.setPitch(currentPitch)
        }
    }

    override fun setVolume(volume: Float) {
        currentVolume = volume.coerceIn(0f, 1f)
    }

    override fun refreshEngines() {
        val engine = tts ?: return
        val rawEngines = runCatching { engine.engines.orEmpty() }.getOrDefault(emptyList())
        val defaultPkg = runCatching { engine.defaultEngine.orEmpty() }.getOrDefault("")
        val defaultLabel = rawEngines.firstOrNull { it.name == defaultPkg }?.label?.takeIf { it.isNotBlank() }
            ?: "Android System"
        val engineProfiles = buildList {
            add(
                TtsEngineProfile(
                    packageName = "",
                    label = "System Default ($defaultLabel)",
                    isSystemDefault = true
                )
            )
            rawEngines
                .sortedBy { it.label }
                .forEach { info ->
                    val label = info.label?.takeIf { it.isNotBlank() } ?: info.name
                    add(
                        TtsEngineProfile(
                            packageName = info.name,
                            label = if (info.name == defaultPkg) "$label (Default)" else label,
                            isSystemDefault = info.name == defaultPkg
                        )
                    )
                }
        }
        _availableEngines.value = engineProfiles

        val activePkg = if (isFallbackInitAttempt || requestedEnginePackage.isBlank()) {
            ""
        } else {
            requestedEnginePackage
        }
        _activeEnginePackage.value = activePkg
        _activeEngineLabel.value = when {
            activePkg.isNotBlank() -> engineProfiles.firstOrNull { it.packageName == activePkg }?.label
                ?: "System Default ($defaultLabel)"
            autoPreferredGoogleEngine && !isFallbackInitAttempt -> {
                val googleLabel = rawEngines.firstOrNull { it.name == GOOGLE_TTS_PACKAGE }?.label
                    ?.takeIf { it.isNotBlank() } ?: "Google Speech Services"
                "Auto ($googleLabel)"
            }
            else -> "System Default ($defaultLabel)"
        }
    }

    override fun refreshVoices() {
        if (!ttsReady) return
        val rawVoices = runCatching { tts?.voices?.toList().orEmpty() }.getOrDefault(emptyList())
        val supportedLangs = setOf("en", "hi", "bn", "mr", "ta", "te", "gu", "kn", "ml", "pa", "ur", "es", "fr", "de", "ja", "ar")
        val langFiltered = rawVoices.filter { voice ->
            voice.locale.language.lowercase(Locale.US) in supportedLangs
        }
        val installedVoices = langFiltered.filter { isUsableInstalledVoice(it) }.ifEmpty { langFiltered }
        val rankedVoices = installedVoices
            .sortedWith(
                compareByDescending<Voice> { scoreVoiceNaturalness(it) }
                    .thenBy { it.locale.toLanguageTag() }
                    .thenBy { it.name }
            )
            .take(40)
            .map { voice ->
                SystemVoiceProfile(
                    id = voice.name,
                    displayName = formatVoiceName(voice),
                    localeTag = voice.locale.toLanguageTag(),
                    isNetworkRequired = voice.isNetworkConnectionRequired
                )
            }
        _availableVoices.value = rankedVoices

        // Update active voice summary immediately
        applyEngineParameters(effectiveLocaleTag())
    }

    override fun release() {
        synchronized(queueLock) {
            activeCompletionCallback = null
            stopInternalLocked(clearQueue = true)
            mainHandler.removeCallbacksAndMessages(null)
            runCatching { tts?.shutdown() }
            tts = null
            ttsReady = false
            lastAppliedLocaleTag = ""
            lastAppliedVoiceName = ""
            _isAvailable.value = false
        }
    }

    private fun stopInternal(clearQueue: Boolean) {
        synchronized(queueLock) {
            stopInternalLocked(clearQueue)
        }
    }

    private fun stopInternalLocked(clearQueue: Boolean) {
        currentUtteranceId = null
        isUtteranceInFlight = false
        runCatching { tts?.stop() }
        _isSpeaking.value = false
        _isPaused.value = false
        _audioAmplitude.value = 0f
        abandonAudioFocus()
        if (clearQueue) {
            sentenceQueue.clear()
            currentSentenceIndex = 0
            _canResume.value = false
        }
    }

    private fun applyEngineParameters(
        targetLocaleTag: String,
        rateOverride: Float = currentRate,
        pitchOverride: Float = currentPitch
    ) {
        val engine = tts ?: return
        engine.setSpeechRate(rateOverride)
        engine.setPitch(pitchOverride)

        val resolution = resolveBestLocaleAndVoice(engine, targetLocaleTag)
        val resolvedTag = resolution.locale.toLanguageTag()
        val resolvedVoiceName = resolution.voice?.name.orEmpty()
        if (resolvedTag != lastAppliedLocaleTag) {
            runCatching { engine.language = resolution.locale }
            lastAppliedLocaleTag = resolvedTag
        }
        if (resolution.voice != null && resolvedVoiceName != lastAppliedVoiceName) {
            runCatching { engine.voice = resolution.voice }
            lastAppliedVoiceName = resolvedVoiceName
        }
        _activeLocaleTag.value = resolvedTag
        _activeVoiceName.value = resolution.voice?.let { formatVoiceName(it) }
            ?: "System Default ($resolvedTag)"
        _activeLanguageStatus.value = resolution.statusMessage
    }

    private fun isUsableInstalledVoice(voice: Voice): Boolean {
        if (voice.quality <= Voice.QUALITY_VERY_LOW) return false
        val notInstalled = voice.features?.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) == true
        return !notInstalled
    }

    private fun resolveBestLocaleAndVoice(engine: TextToSpeech, targetTag: String): VoiceResolution {
        val candidateTags = buildList {
            add(targetTag)
            val baseLang = targetTag.substringBefore("-")
            when (baseLang.lowercase(Locale.US)) {
                "hi" -> {
                    add("hi-IN")
                    add("en-IN")
                    add("en-US")
                }
                "en" -> {
                    if (targetTag.equals("en-IN", ignoreCase = true)) {
                        add("en-US")
                        add("en-GB")
                    } else {
                        add("en-IN")
                        add("en-US")
                    }
                }
                else -> {
                    add("$baseLang-IN")
                    add("en-IN")
                    add("en-US")
                }
            }
        }.distinct()

        val rawVoices = runCatching { engine.voices?.toList().orEmpty() }.getOrDefault(emptyList())
        val installedVoices = rawVoices.filter { isUsableInstalledVoice(it) }.ifEmpty { rawVoices }

        // If user explicitly picked a voice and we are not forced onto a conflicting script
        if (currentVoiceId.isNotBlank()) {
            val explicitVoice = installedVoices.firstOrNull { it.name == currentVoiceId }
            if (explicitVoice != null) {
                val explicitLang = explicitVoice.locale.language
                val wantedLang = targetTag.substringBefore("-")
                val compatible = currentLanguage != VoiceLanguage.AUTO ||
                    explicitLang.equals(wantedLang, ignoreCase = true) ||
                    (wantedLang == "en" && explicitLang == "en")
                if (compatible) {
                    return VoiceResolution(
                        locale = explicitVoice.locale,
                        voice = explicitVoice,
                        statusMessage = "Active: ${formatVoiceName(explicitVoice)}"
                    )
                }
            }
        }

        // Always lock onto the single highest-scoring natural female voice for the detected locale
        for ((index, tag) in candidateTags.withIndex()) {
            val locale = Locale.forLanguageTag(tag)
            val availability = runCatching { engine.isLanguageAvailable(locale) }.getOrDefault(TextToSpeech.LANG_MISSING_DATA)
            val matchingVoices = installedVoices.filter { v ->
                v.locale.toLanguageTag().equals(tag, ignoreCase = true) ||
                    v.locale.language.equals(locale.language, ignoreCase = true)
            }
            if (availability >= TextToSpeech.LANG_AVAILABLE || matchingVoices.isNotEmpty()) {
                val preferredVoice = matchingVoices
                    .sortedWith(compareByDescending<Voice> { scoreVoiceNaturalness(it) }.thenBy { it.name })
                    .firstOrNull()
                val statusMsg = if (index == 0) {
                    "System Voice Active (${locale.toLanguageTag()})"
                } else {
                    "$targetTag pack unavailable; using closest voice (${locale.toLanguageTag()})"
                }
                return VoiceResolution(
                    locale = preferredVoice?.locale ?: locale,
                    voice = preferredVoice,
                    statusMessage = statusMsg
                )
            }
        }

        val fallbackLocale = installedVoices.firstOrNull()?.locale ?: Locale.getDefault()
        val fallbackVoice = installedVoices
            .sortedByDescending { scoreVoiceNaturalness(it) }
            .firstOrNull()
        return VoiceResolution(
            locale = fallbackLocale,
            voice = fallbackVoice,
            statusMessage = "Using device fallback voice (${fallbackLocale.toLanguageTag()})"
        )
    }

    private fun effectiveLocaleTag(): String {
        return LanguageDetector.resolveEffectiveLocaleTag(currentLanguage, currentLocaleTag)
    }

    private fun requestTransientAudioFocus() {
        val am = audioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = audioFocusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .setOnAudioFocusChangeListener(focusChangeListener)
                    .build()
                    .also { audioFocusRequest = it }
                val res = am.requestAudioFocus(req)
                hasAudioFocus = res == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            } else {
                @Suppress("DEPRECATION")
                val res = am.requestAudioFocus(
                    focusChangeListener,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
                )
                hasAudioFocus = res == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            }
        }
    }

    private fun abandonAudioFocus() {
        if (!hasAudioFocus) return
        val am = audioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                audioFocusRequest?.let { am.abandonAudioFocusRequest(it) }
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(focusChangeListener)
            }
        }
        hasAudioFocus = false
    }

    private data class VoiceResolution(
        val locale: Locale,
        val voice: Voice?,
        val statusMessage: String
    )

    companion object {
        private const val GOOGLE_TTS_PACKAGE = "com.google.android.tts"

        /**
         * Scores Android TTS voices to prefer natural-sounding female voices where platform voice IDs indicate them.
         */
        internal fun scoreVoiceNaturalness(voice: Voice): Int {
            return scoreVoiceName(
                name = voice.name,
                localeTag = voice.locale.toLanguageTag(),
                quality = voice.quality,
                isNetwork = voice.isNetworkConnectionRequired
            )
        }

        internal fun scoreVoiceName(
            name: String,
            localeTag: String,
            quality: Int = Voice.QUALITY_NORMAL,
            isNetwork: Boolean = false
        ): Int {
            val lower = name.lowercase(Locale.US)
            var score = 0
            if (localeTag.equals("en-IN", true) || localeTag.equals("hi-IN", true)) score += 15
            if (quality >= Voice.QUALITY_HIGH) score += 25
            else if (quality >= Voice.QUALITY_NORMAL) score += 10

            // Prefer offline-ready local voices slightly over network-required voices for reliability
            if (!isNetwork) score += 10

            // Known female/warm Google TTS & AOSP voice markers (excluding male codes like hid)
            val femaleMarkers = listOf(
                "female", "woman", "sfg", "hia", "hic", "hie", "ena", "enc", "end", "ene", "enf",
                "tpf", "iob", "iol", "sfb", "sfc", "gba", "gbc", "fis",
                "neural", "wavenet", "natural", "samantha", "veena", "lekha"
            )
            val maleMarkers = listOf(
                "male", "-hib-", "-hid-", "-enb-", "-iom-", "-rjs-", "rishi", "daniel", "alex"
            )

            if (femaleMarkers.any { lower.contains(it) }) score += 35
            if (maleMarkers.any { lower.contains(it) && !lower.contains("female") }) score -= 45
            return score
        }

        private fun formatVoiceName(voice: Voice): String {
            val langLabel = when (voice.locale.toLanguageTag()) {
                "hi-IN" -> "Hindi (India)"
                "en-IN" -> "English (India)"
                "en-US" -> "English (US)"
                "en-GB" -> "English (UK)"
                else -> voice.locale.displayName
            }
            val lower = voice.name.lowercase(Locale.US)
            val genderHint = when {
                lower.contains("female") || listOf("sfg", "hia", "hic", "hie", "ena", "enc", "end", "ene", "enf", "tpf", "iob", "sfb", "sfc")
                    .any { lower.contains(it) } -> " • Natural Female"
                else -> ""
            }
            val suffix = voice.name.substringAfterLast("-").take(10)
            return "$langLabel$genderHint • $suffix"
        }
    }
}
