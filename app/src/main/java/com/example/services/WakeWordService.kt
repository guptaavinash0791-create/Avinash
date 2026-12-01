package com.example.services

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import com.example.android.voice.MikasaWakeWordBus
import com.example.android.voice.MikasaWakeWordForegroundService
import com.example.types.WakeMicState
import com.example.types.WakeWordSensitivityLevel
import com.example.types.WakeWordStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.sqrt

/**
 * Pluggable Wake-Word Engine abstraction. Allows future swap to offline Porcupine/TFLite
 * DSP models without altering WakeWordService or VoiceService contracts.
 */
interface WakeWordEngine {
    fun matchesWakePhrase(
        transcript: String,
        wakePhrase: String,
        sensitivity: WakeWordSensitivityLevel
    ): Boolean

    fun extractTrailingCommand(
        transcript: String,
        wakePhrase: String = "Hey Mikasa"
    ): String = ""
}

class DefaultPhraseWakeWordEngine : WakeWordEngine {
    override fun matchesWakePhrase(
        transcript: String,
        wakePhrase: String,
        sensitivity: WakeWordSensitivityLevel
    ): Boolean {
        val normalizedInput = normalize(transcript)
        val normalizedPhrase = normalize(wakePhrase).ifBlank { "hey mikasa" }
        if (normalizedInput.isBlank()) return false

        if (normalizedInput.contains(normalizedPhrase)) return true

        val shortPhrase = normalizedPhrase
            .removePrefix("hey ")
            .removePrefix("ok ")
            .trim()
            .ifBlank { "mikasa" }

        val mediumAliases = listOf(
            "hey $shortPhrase",
            "ok $shortPhrase",
            "hi $shortPhrase",
            "he $shortPhrase",
            "hey mikassa",
            "hey mikasha",
            "hey sara",
            "ok sara",
            "hi sara"
        )
        val highAliases = mediumAliases + listOf(
            shortPhrase,
            "mikassa",
            "mikasha",
            "me kasa",
            "a mikasa",
            "sara"
        )

        return when (sensitivity) {
            WakeWordSensitivityLevel.LOW -> false
            WakeWordSensitivityLevel.MEDIUM -> mediumAliases.any { normalizedInput.contains(it) }
            WakeWordSensitivityLevel.HIGH -> highAliases.any { normalizedInput.contains(it) }
        }
    }

    override fun extractTrailingCommand(transcript: String, wakePhrase: String): String {
        val cleanPhrase = Regex.escape(wakePhrase.trim().ifBlank { "Hey Mikasa" })
        val stripRegex = Regex(
            """(?i)^.*?(?:$cleanPhrase|ok\s+mikasa|hi\s+mikasa|hey\s+mikassa|hey\s+mikasha|mikasa|hey\s+sara|ok\s+sara|hi\s+sara|sara)[,:\s]*"""
        )
        val trimmed = transcript.trim()
        if (!stripRegex.containsMatchIn(trimmed)) return ""
        val remainder = trimmed.replaceFirst(stripRegex, "").trim()
        return if (remainder.length >= 3) remainder else ""
    }

    private fun normalize(raw: String): String {
        return raw.lowercase(Locale.US)
            .replace(Regex("""[^a-z0-9\s]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }
}

/**
 * Pure-JVM Audio VAD & bounded retry coordinator used by MikasaWakeWordForegroundService
 * and unit tests so continuous standby does not rapidly restart SpeechRecognizer during silence.
 */
object WakeWordVadHelper {
    const val MAX_CONSECUTIVE_HARDWARE_ERRORS = 3
    const val MIN_SPEECH_TRIGGER_COOLDOWN_MS = 1400L

    fun thresholdForSensitivity(sensitivity: WakeWordSensitivityLevel): Double {
        return when (sensitivity) {
            WakeWordSensitivityLevel.HIGH -> 650.0
            WakeWordSensitivityLevel.MEDIUM -> 1100.0
            WakeWordSensitivityLevel.LOW -> 1650.0
        }
    }

    fun computeFrameRms(samples: ShortArray, length: Int): Double {
        if (length <= 0) return 0.0
        var sumSquares = 0.0
        val count = length.coerceAtMost(samples.size)
        for (i in 0 until count) {
            val s = samples[i].toDouble()
            sumSquares += s * s
        }
        return sqrt(sumSquares / count)
    }

    fun computeRetryBackoffMs(consecutiveErrors: Int): Long {
        if (consecutiveErrors <= 0) return 0L
        return (1200L * consecutiveErrors).coerceAtMost(5000L)
    }
}

/**
 * Pure-JVM deterministic state machine for wake-word & command-listening lifecycle.
 */
class WakeWordStateMachine(
    initialState: WakeMicState = WakeMicState.IDLE
) {
    private val _state = MutableStateFlow(initialState)
    val state: StateFlow<WakeMicState> = _state.asStateFlow()

    var consecutiveHardwareErrors: Int = 0
        private set

    fun startWakeListening(): WakeMicState {
        consecutiveHardwareErrors = 0
        _state.value = WakeMicState.WAKE_WORD_LISTENING
        return _state.value
    }

    fun onWakePhraseDetected(): Boolean {
        if (_state.value != WakeMicState.WAKE_WORD_LISTENING && _state.value != WakeMicState.IDLE) {
            return false
        }
        consecutiveHardwareErrors = 0
        _state.value = WakeMicState.WAKE_WORD_DETECTED
        return true
    }

    fun beginCommandListening(): WakeMicState {
        _state.value = WakeMicState.COMMAND_LISTENING
        return _state.value
    }

    fun beginProcessing(): WakeMicState {
        _state.value = WakeMicState.PROCESSING
        return _state.value
    }

    fun beginSpeaking(): WakeMicState {
        _state.value = WakeMicState.SPEAKING
        return _state.value
    }

    fun resumeWakeListening(): WakeMicState {
        _state.value = WakeMicState.WAKE_WORD_LISTENING
        return _state.value
    }

    fun stop(): WakeMicState {
        consecutiveHardwareErrors = 0
        _state.value = WakeMicState.IDLE
        return _state.value
    }

    /**
     * Records a hardware/recognizer failure and returns true if bounded retry is still allowed,
     * or false if the service should stop spinning and pause gracefully.
     */
    fun recordHardwareError(): Boolean {
        consecutiveHardwareErrors += 1
        val canRetry = consecutiveHardwareErrors < WakeWordVadHelper.MAX_CONSECUTIVE_HARDWARE_ERRORS
        if (!canRetry) {
            _state.value = WakeMicState.IDLE
        }
        return canRetry
    }

    fun resetErrors() {
        consecutiveHardwareErrors = 0
    }
}

/**
 * Modular Wake-Word interface supporting foreground Android service, sensitivity tiers,
 * battery/permission diagnostics, explicit state machine, and Test Wake Word verification.
 */
interface WakeWordService {
    val wakePhrase: StateFlow<String>
    val status: StateFlow<WakeWordStatus>
    val isSupportedInCurrentPhase: Boolean

    val micState: StateFlow<WakeMicState>
        get() = MutableStateFlow(WakeMicState.IDLE)
    val sensitivity: StateFlow<WakeWordSensitivityLevel>
        get() = MutableStateFlow(WakeWordSensitivityLevel.MEDIUM)
    val detailMessage: StateFlow<String>
        get() = MutableStateFlow("")
    val isListeningActive: StateFlow<Boolean>
        get() = MutableStateFlow(false)
    val wakeTriggers: SharedFlow<String>
        get() = MutableSharedFlow()

    fun setWakePhrase(phrase: String)
    fun setSensitivityLevel(level: WakeWordSensitivityLevel) {}
    fun setSensitivityScore(score: Float) {
        setSensitivityLevel(WakeWordSensitivityLevel.fromScore(score))
    }
    fun requestSetupInfo(): String
    fun startListening(): Boolean
    fun stopListening()
    fun pauseForCommandTurn() {}
    fun resumeAfterCommandTurn() {}
    fun pauseForSpeaking() {}
    fun resumeAfterSpeaking() {}
    fun reportMicState(state: WakeMicState) {}
    fun testWakeWord(): String = requestSetupInfo()
    fun isBatteryOptimizationIgnored(): Boolean = true
    fun refreshEnvironmentStatus(): WakeWordStatus = status.value
}

class AndroidWakeWordService(
    context: Context,
    private val engine: WakeWordEngine = DefaultPhraseWakeWordEngine(),
    private val startForegroundServiceAction: (Intent) -> Unit = { intent ->
        ContextCompat.startForegroundService(context.applicationContext, intent)
    },
    private val stopServiceAction: (Intent) -> Unit = { intent ->
        context.applicationContext.stopService(intent)
    }
) : WakeWordService {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _wakePhrase = MutableStateFlow("Hey Mikasa")
    override val wakePhrase: StateFlow<String> = _wakePhrase.asStateFlow()

    private val _sensitivity = MutableStateFlow(WakeWordSensitivityLevel.MEDIUM)
    override val sensitivity: StateFlow<WakeWordSensitivityLevel> = _sensitivity.asStateFlow()

    private val _status = MutableStateFlow(WakeWordStatus.NOT_CONFIGURED)
    override val status: StateFlow<WakeWordStatus> = _status.asStateFlow()

    private val _micState = MutableStateFlow(WakeMicState.IDLE)
    override val micState: StateFlow<WakeMicState> = _micState.asStateFlow()

    private val _detailMessage = MutableStateFlow("Wake word is off. Enable to listen for \"Hey Mikasa\".")
    override val detailMessage: StateFlow<String> = _detailMessage.asStateFlow()

    private val _isListeningActive = MutableStateFlow(false)
    override val isListeningActive: StateFlow<Boolean> = _isListeningActive.asStateFlow()

    private val _wakeTriggers = MutableSharedFlow<String>(extraBufferCapacity = 4)
    override val wakeTriggers: SharedFlow<String> = _wakeTriggers.asSharedFlow()

    override val isSupportedInCurrentPhase: Boolean = true
    private var enabledByUser: Boolean = false

    init {
        scope.launch {
            MikasaWakeWordBus.serviceRunning.collect { running ->
                _isListeningActive.value = running
            }
        }
        scope.launch {
            MikasaWakeWordBus.status.collect { busStatus ->
                if (enabledByUser || busStatus != WakeWordStatus.NOT_CONFIGURED) {
                    _status.value = busStatus
                }
            }
        }
        scope.launch {
            MikasaWakeWordBus.micState.collect { busMicState ->
                if (enabledByUser || busMicState == WakeMicState.IDLE) {
                    _micState.value = busMicState
                }
            }
        }
        scope.launch {
            MikasaWakeWordBus.detailMessage.collect { msg ->
                if (enabledByUser || msg.isNotBlank()) {
                    _detailMessage.value = msg
                }
            }
        }
        scope.launch {
            MikasaWakeWordBus.wakeEvents.collect { phrase ->
                _wakeTriggers.tryEmit(phrase)
            }
        }
    }

    override fun setWakePhrase(phrase: String) {
        _wakePhrase.value = phrase.trim().ifBlank { "Hey Mikasa" }
    }

    override fun setSensitivityLevel(level: WakeWordSensitivityLevel) {
        _sensitivity.value = level
        if (_isListeningActive.value) {
            startListening()
        }
    }

    override fun reportMicState(state: WakeMicState) {
        _micState.value = state
        MikasaWakeWordBus.updateMicState(state)
    }

    override fun requestSetupInfo(): String {
        val nextStatus = refreshEnvironmentStatus()
        return when (nextStatus) {
            WakeWordStatus.MIC_PERMISSION_DENIED ->
                "Microphone permission required before starting \"${_wakePhrase.value}\" wake detection."
            WakeWordStatus.UNSUPPORTED_BACKGROUND ->
                "Android SpeechRecognizer is unavailable on this device. Tap mic manually instead."
            WakeWordStatus.BATTERY_RESTRICTED ->
                "Wake Word ready, lekin battery optimization active hai — background reliability ke liye Unrestricted battery mode recommend hai."
            else ->
                "Foreground wake listener ready for \"${_wakePhrase.value}\" (${_sensitivity.value.label} sensitivity)."
        }
    }

    override fun startListening(): Boolean {
        enabledByUser = true
        if (!hasMicPermission()) {
            _status.value = WakeWordStatus.MIC_PERMISSION_DENIED
            _micState.value = WakeMicState.IDLE
            _isListeningActive.value = false
            _detailMessage.value = "Microphone permission not granted. Allow Microphone first."
            return false
        }
        if (!isSpeechRecognizerPresent()) {
            _status.value = WakeWordStatus.UNSUPPORTED_BACKGROUND
            _micState.value = WakeMicState.IDLE
            _isListeningActive.value = false
            _detailMessage.value = "SpeechRecognizer service is unavailable on this device."
            return false
        }

        val batteryOk = isBatteryOptimizationIgnored()
        val intent = Intent(appContext, MikasaWakeWordForegroundService::class.java).apply {
            action = MikasaWakeWordForegroundService.ACTION_START
            putExtra(MikasaWakeWordForegroundService.EXTRA_WAKE_PHRASE, _wakePhrase.value)
            putExtra(MikasaWakeWordForegroundService.EXTRA_SENSITIVITY, _sensitivity.value.name)
        }
        return runCatching {
            startForegroundServiceAction(intent)
            _isListeningActive.value = true
            _micState.value = WakeMicState.WAKE_WORD_LISTENING
            _status.value = if (batteryOk) WakeWordStatus.LISTENING else WakeWordStatus.BATTERY_RESTRICTED
            _detailMessage.value = if (batteryOk) {
                "Foreground mic standby listening for \"${_wakePhrase.value}\" (${_sensitivity.value.label})."
            } else {
                "Listening in foreground; disable battery optimization for reliable standby."
            }
            true
        }.getOrElse { err ->
            _isListeningActive.value = false
            _micState.value = WakeMicState.IDLE
            _status.value = WakeWordStatus.UNSUPPORTED_BACKGROUND
            _detailMessage.value = err.message ?: "Unable to start Wake Word foreground service."
            false
        }
    }

    override fun stopListening() {
        enabledByUser = false
        _isListeningActive.value = false
        _micState.value = WakeMicState.IDLE
        _status.value = WakeWordStatus.NOT_CONFIGURED
        _detailMessage.value = "Wake word stopped."
        val intent = Intent(appContext, MikasaWakeWordForegroundService::class.java).apply {
            action = MikasaWakeWordForegroundService.ACTION_STOP
        }
        runCatching { stopServiceAction(intent) }
    }

    override fun pauseForCommandTurn() {
        if (!_isListeningActive.value) return
        _micState.value = WakeMicState.COMMAND_LISTENING
        val intent = Intent(appContext, MikasaWakeWordForegroundService::class.java).apply {
            action = MikasaWakeWordForegroundService.ACTION_PAUSE_FOR_COMMAND
        }
        runCatching { appContext.startService(intent) }
    }

    override fun resumeAfterCommandTurn() {
        if (!enabledByUser || !hasMicPermission()) return
        _micState.value = WakeMicState.WAKE_WORD_LISTENING
        val intent = Intent(appContext, MikasaWakeWordForegroundService::class.java).apply {
            action = MikasaWakeWordForegroundService.ACTION_RESUME_AFTER_COMMAND
        }
        runCatching { appContext.startService(intent) }
    }

    override fun pauseForSpeaking() {
        if (!_isListeningActive.value) return
        _micState.value = WakeMicState.SPEAKING
        val intent = Intent(appContext, MikasaWakeWordForegroundService::class.java).apply {
            action = MikasaWakeWordForegroundService.ACTION_PAUSE_FOR_SPEAKING
        }
        runCatching { appContext.startService(intent) }
    }

    override fun resumeAfterSpeaking() {
        if (!enabledByUser || !hasMicPermission()) return
        _micState.value = WakeMicState.WAKE_WORD_LISTENING
        val intent = Intent(appContext, MikasaWakeWordForegroundService::class.java).apply {
            action = MikasaWakeWordForegroundService.ACTION_RESUME_AFTER_SPEAKING
        }
        runCatching { appContext.startService(intent) }
    }

    override fun testWakeWord(): String {
        val sampleMatch = engine.matchesWakePhrase(_wakePhrase.value, _wakePhrase.value, _sensitivity.value)
        if (!hasMicPermission()) {
            _status.value = WakeWordStatus.MIC_PERMISSION_DENIED
            _micState.value = WakeMicState.IDLE
            _detailMessage.value = "Wake engine test: Microphone permission required for live capture."
            return _detailMessage.value
        }
        if (!sampleMatch) {
            return "Wake phrase \"${_wakePhrase.value}\" matcher check failed."
        }
        _status.value = WakeWordStatus.TRIGGERED
        _micState.value = WakeMicState.WAKE_WORD_DETECTED
        _detailMessage.value = "Test Wake Word matched \"${_wakePhrase.value}\" (${_sensitivity.value.label})."
        _wakeTriggers.tryEmit(_wakePhrase.value)
        return _detailMessage.value
    }

    override fun isBatteryOptimizationIgnored(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
        val pm = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
        return runCatching { pm.isIgnoringBatteryOptimizations(appContext.packageName) }.getOrDefault(true)
    }

    override fun refreshEnvironmentStatus(): WakeWordStatus {
        val next = when {
            !hasMicPermission() -> WakeWordStatus.MIC_PERMISSION_DENIED
            !isSpeechRecognizerPresent() -> WakeWordStatus.UNSUPPORTED_BACKGROUND
            _isListeningActive.value && !isBatteryOptimizationIgnored() -> WakeWordStatus.BATTERY_RESTRICTED
            _isListeningActive.value -> WakeWordStatus.LISTENING
            enabledByUser -> WakeWordStatus.READY
            else -> WakeWordStatus.NOT_CONFIGURED
        }
        _status.value = next
        if (!_isListeningActive.value) {
            _micState.value = WakeMicState.IDLE
        }
        return next
    }

    private fun hasMicPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun isSpeechRecognizerPresent(): Boolean {
        return runCatching { SpeechRecognizer.isRecognitionAvailable(appContext) }.getOrDefault(false)
    }
}

class Phase2WakeWordService(
    initialPhrase: String = "Hey Mikasa"
) : WakeWordService {

    private val _wakePhrase = MutableStateFlow(initialPhrase)
    override val wakePhrase: StateFlow<String> = _wakePhrase.asStateFlow()

    private val _status = MutableStateFlow(WakeWordStatus.NOT_CONFIGURED)
    override val status: StateFlow<WakeWordStatus> = _status.asStateFlow()

    override val isSupportedInCurrentPhase: Boolean = false

    override fun setWakePhrase(phrase: String) {
        _wakePhrase.value = phrase.trim().ifBlank { "Hey Mikasa" }
    }

    override fun requestSetupInfo(): String {
        _status.value = WakeWordStatus.UNSUPPORTED_BACKGROUND
        return "Background wake word requires Android native foreground service (Phase 3) for \"${_wakePhrase.value}\"."
    }

    override fun startListening(): Boolean {
        return false
    }

    override fun stopListening() = Unit
}
