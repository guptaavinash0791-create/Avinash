package com.example.android.voice

import android.Manifest
import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.services.DefaultPhraseWakeWordEngine
import com.example.services.WakeWordEngine
import com.example.services.WakeWordStateMachine
import com.example.services.WakeWordVadHelper
import com.example.types.WakeMicState
import com.example.types.WakeWordSensitivityLevel
import com.example.types.WakeWordStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Shared in-process state bridge between MikasaWakeWordForegroundService and AndroidWakeWordService.
 */
object MikasaWakeWordBus {
    private val _serviceRunning = MutableStateFlow(false)
    val serviceRunning: StateFlow<Boolean> = _serviceRunning.asStateFlow()

    private val _status = MutableStateFlow(WakeWordStatus.NOT_CONFIGURED)
    val status: StateFlow<WakeWordStatus> = _status.asStateFlow()

    private val _micState = MutableStateFlow(WakeMicState.IDLE)
    val micState: StateFlow<WakeMicState> = _micState.asStateFlow()

    private val _detailMessage = MutableStateFlow("Wake word is inactive.")
    val detailMessage: StateFlow<String> = _detailMessage.asStateFlow()

    private val _pausedForCommand = MutableStateFlow(false)
    val pausedForCommand: StateFlow<Boolean> = _pausedForCommand.asStateFlow()

    private val _pausedForSpeaking = MutableStateFlow(false)
    val pausedForSpeaking: StateFlow<Boolean> = _pausedForSpeaking.asStateFlow()

    private val _wakeEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val wakeEvents: SharedFlow<String> = _wakeEvents.asSharedFlow()

    fun updateState(
        running: Boolean,
        status: WakeWordStatus,
        message: String,
        micState: WakeMicState? = null
    ) {
        _serviceRunning.value = running
        _status.value = status
        _detailMessage.value = message
        if (micState != null) {
            _micState.value = micState
        }
    }

    fun updateMicState(micState: WakeMicState) {
        _micState.value = micState
    }

    fun setPausedForCommand(paused: Boolean) {
        _pausedForCommand.value = paused
    }

    fun setPausedForSpeaking(paused: Boolean) {
        _pausedForSpeaking.value = paused
    }

    fun isStandbyPaused(): Boolean = _pausedForCommand.value || _pausedForSpeaking.value

    fun emitWakeDetected(phrase: String) {
        _wakeEvents.tryEmit(phrase)
    }
}

/**
 * Android Foreground Microphone Service for continuous "Hey Mikasa" wake-word standby.
 *
 * Key architecture fix (eliminates mic OFF/ON restart loop):
 * - Runs ONE synchronized AudioRecord PCM stream + energy VAD in passive standby (`WAKE_WORD_LISTENING`).
 * - Never repeatedly creates/destroys/restarts SpeechRecognizer during silence.
 * - Only invokes a single SpeechRecognizer verification window when sustained speech energy crosses
 *   sensitivity threshold, with bounded retry/cooldown so hardware errors never loop infinitely.
 * - Cleanly releases AudioRecord while handing off the microphone to COMMAND_LISTENING.
 */
class MikasaWakeWordForegroundService : Service() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val wakeEngine: WakeWordEngine = DefaultPhraseWakeWordEngine()
    private val stateMachine = WakeWordStateMachine(WakeMicState.IDLE)

    private val micLock = Any()
    private val vadLoopActive = AtomicBoolean(false)
    private var vadJob: Job? = null
    private var audioRecord: AudioRecord? = null
    private var speechRecognizer: SpeechRecognizer? = null

    @Volatile
    private var isVerifierRunning = false

    @Volatile
    private var lastVerifierMillis = 0L

    private var wakePhrase: String = "Hey Mikasa"
    private var sensitivity: WakeWordSensitivityLevel = WakeWordSensitivityLevel.MEDIUM

    @Volatile
    private var isStopping = false

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> handleScreenLockedOrOff()
                Intent.ACTION_USER_PRESENT, Intent.ACTION_SCREEN_ON -> handleScreenUnlockedOrOn()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(screenReceiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            registerReceiver(screenReceiver, filter)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopWakeServiceCleanly()
                return START_NOT_STICKY
            }

            ACTION_PAUSE_FOR_COMMAND -> {
                MikasaWakeWordBus.setPausedForCommand(true)
                stateMachine.beginCommandListening()
                MikasaWakeWordBus.updateMicState(WakeMicState.COMMAND_LISTENING)
                stopVadAndAudioRecord()
                destroyRecognizerOnly()
                updateNotification("Mikasa is listening to your command…")
                return START_STICKY
            }

            ACTION_RESUME_AFTER_COMMAND -> {
                MikasaWakeWordBus.setPausedForCommand(false)
                if (!MikasaWakeWordBus.pausedForSpeaking.value && !isScreenLocked()) {
                    stateMachine.resumeWakeListening()
                    MikasaWakeWordBus.updateState(
                        running = true,
                        status = WakeWordStatus.LISTENING,
                        message = "Standby active for \"$wakePhrase\" (${sensitivity.label}).",
                        micState = WakeMicState.WAKE_WORD_LISTENING
                    )
                    updateNotification("Standby for \"$wakePhrase\" (${sensitivity.label})")
                    startContinuousVadStandby()
                }
                return START_STICKY
            }

            ACTION_PAUSE_FOR_SPEAKING -> {
                MikasaWakeWordBus.setPausedForSpeaking(true)
                stateMachine.beginSpeaking()
                MikasaWakeWordBus.updateMicState(WakeMicState.SPEAKING)
                stopVadAndAudioRecord()
                destroyRecognizerOnly()
                return START_STICKY
            }

            ACTION_RESUME_AFTER_SPEAKING -> {
                MikasaWakeWordBus.setPausedForSpeaking(false)
                if (!MikasaWakeWordBus.pausedForCommand.value && !isScreenLocked()) {
                    stateMachine.resumeWakeListening()
                    MikasaWakeWordBus.updateState(
                        running = true,
                        status = WakeWordStatus.LISTENING,
                        message = "Standby active for \"$wakePhrase\" (${sensitivity.label}).",
                        micState = WakeMicState.WAKE_WORD_LISTENING
                    )
                    updateNotification("Standby for \"$wakePhrase\" (${sensitivity.label})")
                    startContinuousVadStandby()
                }
                return START_STICKY
            }
        }

        wakePhrase = intent?.getStringExtra(EXTRA_WAKE_PHRASE)?.trim()?.ifBlank { "Hey Mikasa" } ?: wakePhrase
        val sensName = intent?.getStringExtra(EXTRA_SENSITIVITY)
        if (!sensName.isNullOrBlank()) {
            sensitivity = runCatching { WakeWordSensitivityLevel.valueOf(sensName) }
                .getOrDefault(WakeWordSensitivityLevel.MEDIUM)
        }

        if (!hasMicPermission()) {
            stateMachine.stop()
            MikasaWakeWordBus.updateState(
                running = false,
                status = WakeWordStatus.MIC_PERMISSION_DENIED,
                message = "Microphone permission required before starting Wake Word service.",
                micState = WakeMicState.IDLE
            )
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = buildNotification("Standby for \"$wakePhrase\" (${sensitivity.label})")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        isStopping = false
        MikasaWakeWordBus.setPausedForCommand(false)
        if (isScreenLocked()) {
            handleScreenLockedOrOff()
        } else {
            stateMachine.startWakeListening()
            MikasaWakeWordBus.updateState(
                running = true,
                status = WakeWordStatus.LISTENING,
                message = "Continuous VAD standby active for \"$wakePhrase\" (${sensitivity.label}).",
                micState = WakeMicState.WAKE_WORD_LISTENING
            )
            startContinuousVadStandby()
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        isStopping = true
        runCatching { unregisterReceiver(screenReceiver) }
        mainHandler.removeCallbacksAndMessages(null)
        stopVadAndAudioRecord()
        destroyRecognizerOnly()
        serviceScope.cancel()
        stateMachine.stop()
        MikasaWakeWordBus.updateState(
            running = false,
            status = WakeWordStatus.NOT_CONFIGURED,
            message = "Wake word foreground service stopped.",
            micState = WakeMicState.IDLE
        )
        super.onDestroy()
    }

    private fun stopWakeServiceCleanly() {
        isStopping = true
        mainHandler.removeCallbacksAndMessages(null)
        stopVadAndAudioRecord()
        destroyRecognizerOnly()
        stateMachine.stop()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        stopSelf()
    }

    private fun handleScreenLockedOrOff() {
        stopVadAndAudioRecord()
        destroyRecognizerOnly()
        MikasaWakeWordBus.updateState(
            running = true,
            status = WakeWordStatus.PAUSED_SCREEN_LOCKED,
            message = "Screen locked: continuous mic standby paused safely until screen unlocks.",
            micState = WakeMicState.IDLE
        )
        updateNotification("Paused while screen locked • Tap to open Mikasa")
    }

    private fun handleScreenUnlockedOrOn() {
        if (isStopping || isScreenLocked() || MikasaWakeWordBus.isStandbyPaused()) return
        stateMachine.resumeWakeListening()
        MikasaWakeWordBus.updateState(
            running = true,
            status = WakeWordStatus.LISTENING,
            message = "Standby active for \"$wakePhrase\" (${sensitivity.label}).",
            micState = WakeMicState.WAKE_WORD_LISTENING
        )
        updateNotification("Standby for \"$wakePhrase\" (${sensitivity.label})")
        startContinuousVadStandby()
    }

    private fun isScreenLocked(): Boolean {
        val km = getSystemService(KEYGUARD_SERVICE) as? KeyguardManager
        val pm = getSystemService(POWER_SERVICE) as? PowerManager
        val interactive = pm?.isInteractive ?: true
        val locked = km?.isKeyguardLocked ?: false
        return !interactive || locked
    }

    private fun hasMicPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Opens ONE synchronized AudioRecord stream and monitors RMS energy without restarting the mic.
     * Triggers SpeechRecognizer phrase verification only when real speech is detected.
     */
    @SuppressLint("MissingPermission")
    private fun startContinuousVadStandby() {
        if (isStopping || MikasaWakeWordBus.isStandbyPaused() || isScreenLocked() || isVerifierRunning) {
            return
        }
        if (!hasMicPermission()) {
            stopWakeServiceCleanly()
            return
        }
        if (!vadLoopActive.compareAndSet(false, true)) {
            return
        }

        vadJob?.cancel()
        vadJob = serviceScope.launch {
            val sampleRate = 16000
            val minBuf = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(3200)
            val frameSamples = 1280 // 80ms frame at 16kHz
            val buffer = ShortArray(frameSamples)

            val record: AudioRecord? = synchronized(micLock) {
                runCatching {
                    AudioRecord(
                        MediaRecorder.AudioSource.VOICE_RECOGNITION,
                        sampleRate,
                        AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,
                        minBuf * 2
                    ).takeIf { it.state == AudioRecord.STATE_INITIALIZED }
                }.getOrNull().also { audioRecord = it }
            }

            if (record == null) {
                vadLoopActive.set(false)
                val canRetry = stateMachine.recordHardwareError()
                if (!canRetry) {
                    MikasaWakeWordBus.updateState(
                        running = false,
                        status = WakeWordStatus.UNSUPPORTED_BACKGROUND,
                        message = "Microphone hardware busy or unavailable for continuous standby.",
                        micState = WakeMicState.IDLE
                    )
                    stopWakeServiceCleanly()
                } else {
                    delay(WakeWordVadHelper.computeRetryBackoffMs(stateMachine.consecutiveHardwareErrors))
                    if (!isStopping && !MikasaWakeWordBus.pausedForCommand.value) {
                        startContinuousVadStandby()
                    }
                }
                return@launch
            }

            try {
                synchronized(micLock) {
                    runCatching { record.startRecording() }
                }
                var speechFrames = 0
                while (isActive &&
                    !isStopping &&
                    !MikasaWakeWordBus.pausedForCommand.value &&
                    !isScreenLocked() &&
                    !isVerifierRunning
                ) {
                    val readCount = record.read(buffer, 0, frameSamples)
                    if (readCount <= 0) {
                        delay(40L)
                        continue
                    }

                    val rms = WakeWordVadHelper.computeFrameRms(buffer, readCount)
                    val threshold = WakeWordVadHelper.thresholdForSensitivity(sensitivity)
                    if (rms >= threshold) {
                        speechFrames += 1
                    } else {
                        speechFrames = 0
                    }

                    val now = System.currentTimeMillis()
                    if (speechFrames >= 2 &&
                        (now - lastVerifierMillis) >= WakeWordVadHelper.MIN_SPEECH_TRIGGER_COOLDOWN_MS
                    ) {
                        lastVerifierMillis = now
                        speechFrames = 0
                        break
                    }
                }
            } finally {
                releaseAudioRecordLocked()
                vadLoopActive.set(false)
            }

            if (!isStopping &&
                !MikasaWakeWordBus.pausedForCommand.value &&
                !isScreenLocked() &&
                !isVerifierRunning
            ) {
                mainHandler.post { verifySpeechUtteranceOnce() }
            }
        }
    }

    private fun stopVadAndAudioRecord() {
        vadJob?.cancel()
        vadJob = null
        vadLoopActive.set(false)
        releaseAudioRecordLocked()
    }

    private fun releaseAudioRecordLocked() {
        synchronized(micLock) {
            runCatching { audioRecord?.stop() }
            runCatching { audioRecord?.release() }
            audioRecord = null
        }
    }

    private fun verifySpeechUtteranceOnce() {
        if (isStopping || MikasaWakeWordBus.pausedForCommand.value || isScreenLocked() || isVerifierRunning) {
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            MikasaWakeWordBus.updateState(
                running = true,
                status = WakeWordStatus.UNSUPPORTED_BACKGROUND,
                message = "Device SpeechRecognizer service is unavailable for wake phrase verification.",
                micState = WakeMicState.IDLE
            )
            return
        }

        isVerifierRunning = true
        runCatching {
            destroyRecognizerOnly()
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) = Unit
                    override fun onBeginningOfSpeech() = Unit
                    override fun onRmsChanged(rmsdB: Float) = Unit
                    override fun onBufferReceived(buffer: ByteArray?) = Unit
                    override fun onEndOfSpeech() = Unit

                    override fun onPartialResults(partialResults: Bundle?) {
                        val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                        checkMatches(matches)
                    }

                    override fun onResults(results: Bundle?) {
                        isVerifierRunning = false
                        stateMachine.resetErrors()
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                        if (!checkMatches(matches)) {
                            destroyRecognizerOnly()
                            if (!isStopping && !MikasaWakeWordBus.pausedForCommand.value) {
                                startContinuousVadStandby()
                            }
                        }
                    }

                    override fun onError(error: Int) {
                        isVerifierRunning = false
                        destroyRecognizerOnly()
                        when (error) {
                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                                MikasaWakeWordBus.updateState(
                                    running = false,
                                    status = WakeWordStatus.MIC_PERMISSION_DENIED,
                                    message = "Microphone permission revoked.",
                                    micState = WakeMicState.IDLE
                                )
                                stopWakeServiceCleanly()
                            }
                            SpeechRecognizer.ERROR_NO_MATCH,
                            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                                // Silence or unintelligible noise is normal; simply return to passive VAD standby
                                stateMachine.resetErrors()
                                if (!isStopping && !MikasaWakeWordBus.pausedForCommand.value) {
                                    startContinuousVadStandby()
                                }
                            }
                            else -> {
                                val canRetry = stateMachine.recordHardwareError()
                                if (!canRetry) {
                                    MikasaWakeWordBus.updateState(
                                        running = true,
                                        status = WakeWordStatus.READY,
                                        message = "Wake verifier paused after repeated mic errors. Tap mic or toggle Wake Word to retry.",
                                        micState = WakeMicState.IDLE
                                    )
                                } else {
                                    val backoff = WakeWordVadHelper.computeRetryBackoffMs(stateMachine.consecutiveHardwareErrors)
                                    mainHandler.postDelayed({
                                        if (!isStopping && !MikasaWakeWordBus.pausedForCommand.value) {
                                            startContinuousVadStandby()
                                        }
                                    }, backoff)
                                }
                            }
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) = Unit
                })
            }

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 950L)
            }
            speechRecognizer?.startListening(intent)
        }.onFailure {
            isVerifierRunning = false
            destroyRecognizerOnly()
            val canRetry = stateMachine.recordHardwareError()
            if (canRetry) {
                val backoff = WakeWordVadHelper.computeRetryBackoffMs(stateMachine.consecutiveHardwareErrors)
                mainHandler.postDelayed({
                    if (!isStopping && !MikasaWakeWordBus.pausedForCommand.value) {
                        startContinuousVadStandby()
                    }
                }, backoff)
            } else {
                stopWakeServiceCleanly()
            }
        }
    }

    private fun checkMatches(candidates: List<String>): Boolean {
        val matched = candidates.firstOrNull { candidate ->
            wakeEngine.matchesWakePhrase(candidate, wakePhrase, sensitivity)
        } ?: return false

        isVerifierRunning = false
        stopVadAndAudioRecord()
        destroyRecognizerOnly()
        stateMachine.onWakePhraseDetected()
        MikasaWakeWordBus.setPausedForCommand(true)
        MikasaWakeWordBus.updateState(
            running = true,
            status = WakeWordStatus.TRIGGERED,
            message = "Wake phrase \"$wakePhrase\" detected!",
            micState = WakeMicState.WAKE_WORD_DETECTED
        )
        MikasaWakeWordBus.emitWakeDetected(matched)
        return true
    }

    private fun destroyRecognizerOnly() {
        runCatching { speechRecognizer?.cancel() }
        runCatching { speechRecognizer?.destroy() }
        speechRecognizer = null
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                "Mikasa Wake Word Listener",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Active only when \"Hey Mikasa\" hands-free wake detection is turned ON."
                setShowBadge(false)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(contentText: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingOpen = PendingIntent.getActivity(
            this,
            101,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, MikasaWakeWordForegroundService::class.java).apply {
            action = ACTION_STOP
        }
        val pendingStop = PendingIntent.getService(
            this,
            102,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Mikasa AI • Wake Word")
            .setContentText(contentText)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(pendingOpen)
            .addAction(0, "Stop", pendingStop)
            .build()
    }

    private fun updateNotification(contentText: String) {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        nm.notify(NOTIFICATION_ID, buildNotification(contentText))
    }

    companion object {
        const val NOTIFICATION_CHANNEL_ID = "mikasa_wake_word_channel"
        const val NOTIFICATION_ID = 4102
        const val ACTION_START = "com.example.android.voice.ACTION_START_WAKE"
        const val ACTION_STOP = "com.example.android.voice.ACTION_STOP_WAKE"
        const val ACTION_PAUSE_FOR_COMMAND = "com.example.android.voice.ACTION_PAUSE_FOR_COMMAND"
        const val ACTION_RESUME_AFTER_COMMAND = "com.example.android.voice.ACTION_RESUME_AFTER_COMMAND"
        const val ACTION_PAUSE_FOR_SPEAKING = "com.example.android.voice.ACTION_PAUSE_FOR_SPEAKING"
        const val ACTION_RESUME_AFTER_SPEAKING = "com.example.android.voice.ACTION_RESUME_AFTER_SPEAKING"
        const val EXTRA_WAKE_PHRASE = "extra_wake_phrase"
        const val EXTRA_SENSITIVITY = "extra_sensitivity"
    }
}
