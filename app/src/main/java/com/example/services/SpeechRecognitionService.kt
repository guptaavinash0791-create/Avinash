package com.example.services

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.example.types.VoiceLanguage
import com.example.utils.LanguageDetector
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Modular Speech Recognition contract so Android native SpeechRecognizer or future
 * Whisper/Gemini Live streams can plug in cleanly.
 */
interface SpeechRecognitionService {
    val isListening: StateFlow<Boolean>
    val partialTranscript: StateFlow<String>
    val rmsAmplitude: StateFlow<Float>

    fun isAvailable(): Boolean
    fun setPreferredLocaleTag(localeTag: String) {}
    fun createFallbackRecognizerIntent(language: VoiceLanguage): Intent
    fun startListening(
        language: VoiceLanguage,
        onResult: (String) -> Unit,
        onError: (String) -> Unit
    )
    fun stopListening()
    fun cancel()
    fun release()
}

class AndroidSpeechRecognitionService(
    context: Context
) : SpeechRecognitionService {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null

    private val _isListening = MutableStateFlow(false)
    override val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    override val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    private val _rmsAmplitude = MutableStateFlow(0f)
    override val rmsAmplitude: StateFlow<Float> = _rmsAmplitude.asStateFlow()

    private var onResultCallback: ((String) -> Unit)? = null
    private var onErrorCallback: ((String) -> Unit)? = null
    private var preferredLocaleTag: String = "en-IN"
    @Volatile
    private var sessionActive: Boolean = false

    override fun setPreferredLocaleTag(localeTag: String) {
        if (localeTag.isNotBlank()) {
            preferredLocaleTag = localeTag.trim()
        }
    }

    override fun isAvailable(): Boolean {
        return runCatching {
            SpeechRecognizer.isRecognitionAvailable(appContext)
        }.getOrDefault(false)
    }

    override fun createFallbackRecognizerIntent(language: VoiceLanguage): Intent {
        val effectiveLocale = LanguageDetector.resolveEffectiveLocaleTag(language, preferredLocaleTag)
        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, effectiveLocale)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Mikasa is listening…")
        }
    }

    override fun startListening(
        language: VoiceLanguage,
        onResult: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        if (!isAvailable()) {
            _isListening.value = false
            onError("Voice input is not supported on this device.")
            return
        }

        mainHandler.post {
            runCatching {
                if (sessionActive) {
                    runCatching { speechRecognizer?.cancel() }
                    sessionActive = false
                }
                onResultCallback = onResult
                onErrorCallback = onError
                _partialTranscript.value = ""
                _rmsAmplitude.value = 0f

                if (speechRecognizer == null) {
                    speechRecognizer = SpeechRecognizer.createSpeechRecognizer(appContext).apply {
                        setRecognitionListener(createListener())
                    }
                }

                val effectiveLocale = LanguageDetector.resolveEffectiveLocaleTag(language, preferredLocaleTag)
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(
                        RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                        RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                    )
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, effectiveLocale)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1600L)
                    putExtra(
                        RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS,
                        1200L
                    )
                }

                sessionActive = true
                _isListening.value = true
                speechRecognizer?.startListening(intent)
            }.onFailure {
                sessionActive = false
                _isListening.value = false
                _rmsAmplitude.value = 0f
                onError("Voice input is not supported on this device.")
            }
        }
    }

    override fun stopListening() {
        mainHandler.post {
            sessionActive = false
            runCatching { speechRecognizer?.stopListening() }
            _isListening.value = false
            _rmsAmplitude.value = 0f
        }
    }

    override fun cancel() {
        mainHandler.post {
            sessionActive = false
            onResultCallback = null
            onErrorCallback = null
            runCatching { speechRecognizer?.cancel() }
            _isListening.value = false
            _partialTranscript.value = ""
            _rmsAmplitude.value = 0f
        }
    }

    override fun release() {
        mainHandler.post {
            sessionActive = false
            onResultCallback = null
            onErrorCallback = null
            runCatching { speechRecognizer?.destroy() }
            speechRecognizer = null
            _isListening.value = false
            _partialTranscript.value = ""
            _rmsAmplitude.value = 0f
        }
    }

    private fun createListener(): RecognitionListener {
        return object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                _isListening.value = true
            }

            override fun onBeginningOfSpeech() {
                _isListening.value = true
            }

            override fun onRmsChanged(rmsdB: Float) {
                // Normalize Android speech RMS (-2..10 dB typical) to 0..1
                val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                _rmsAmplitude.value = normalized
            }

            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() {
                _rmsAmplitude.value = 0.1f
            }

            override fun onError(error: Int) {
                sessionActive = false
                _isListening.value = false
                _rmsAmplitude.value = 0f
                val message = mapSpeechError(error)
                val cb = onErrorCallback
                onErrorCallback = null
                onResultCallback = null
                cb?.invoke(message)
            }

            override fun onResults(results: Bundle?) {
                sessionActive = false
                _isListening.value = false
                _rmsAmplitude.value = 0f
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val transcript = matches?.firstOrNull()?.trim().orEmpty()
                _partialTranscript.value = transcript

                val resCb = onResultCallback
                val errCb = onErrorCallback
                onResultCallback = null
                onErrorCallback = null

                if (transcript.isNotEmpty()) {
                    resCb?.invoke(transcript)
                } else {
                    errCb?.invoke("Main sun nahi paayi. Dobara bolo.")
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                    .orEmpty()
                if (partial.isNotEmpty()) {
                    _partialTranscript.value = partial
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        }
    }

    private fun mapSpeechError(errorCode: Int): String {
        return when (errorCode) {
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
            SpeechRecognizer.ERROR_NO_MATCH ->
                "Main sun nahi paayi. Dobara bolo."
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                "Microphone permission denied."
            SpeechRecognizer.ERROR_NETWORK,
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                "Internet connection check karo."
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY ->
                "Voice service busy hai. Ek second baad dobara try karo."
            else ->
                "Voice recognition start nahi ho paya. Dobara try karo."
        }
    }
}
