package com.example.services

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import com.example.types.ElevenLabsConnectionStatus
import com.example.types.ElevenLabsDiagnostics
import com.example.types.ElevenLabsErrorCategory
import com.example.types.ElevenLabsNormalizedError
import com.example.types.ElevenLabsVoiceProfile
import com.example.types.VoiceDebugEvent
import com.example.types.VoiceSettings
import com.example.utils.DetectedSpeechLanguage
import com.example.utils.Helpers
import com.example.utils.LanguageDetectionResult
import com.example.utils.LanguageDetector
import com.example.utils.SpeechTextNormalizer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

/**
 * Abstraction for ElevenLabs API endpoints.
 * Default connects directly to ElevenLabs REST API; can be swapped to a backend proxy
 * in future phases without modifying Mikasa's chat or voice UI.
 */
interface ElevenLabsEndpointProvider {
    fun voicesUrl(): String
    fun textToSpeechUrl(voiceId: String): String
    fun applyAuthHeaders(builder: Request.Builder, apiKey: String): Request.Builder
}

class DirectElevenLabsEndpointProvider(
    private val baseUrl: String = DEFAULT_BASE_URL
) : ElevenLabsEndpointProvider {
    override fun voicesUrl(): String = "$baseUrl/voices"

    override fun textToSpeechUrl(voiceId: String): String =
        "$baseUrl/text-to-speech/${voiceId.trim()}"

    override fun applyAuthHeaders(builder: Request.Builder, apiKey: String): Request.Builder {
        return builder.addHeader("xi-api-key", apiKey)
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://api.elevenlabs.io/v1"
    }
}

interface AudioPlaybackController {
    fun playFile(
        file: File,
        volume: Float,
        onStarted: () -> Unit,
        onCompleted: () -> Unit,
        onError: (String) -> Unit
    )
    fun pause()
    fun resume()
    fun stop()
    fun setVolume(volume: Float)
    fun release()
}

class AndroidMediaAudioPlaybackController : AudioPlaybackController {
    private var mediaPlayer: MediaPlayer? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var activeCompletion: (() -> Unit)? = null

    override fun playFile(
        file: File,
        volume: Float,
        onStarted: () -> Unit,
        onCompleted: () -> Unit,
        onError: (String) -> Unit
    ) {
        stop()
        try {
            val vol = volume.coerceIn(0f, 1f)
            activeCompletion = onCompleted
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setDataSource(file.absolutePath)
                setVolume(vol, vol)
                setOnPreparedListener { mp ->
                    mainHandler.post {
                        onStarted()
                        mp.start()
                    }
                }
                setOnCompletionListener {
                    mainHandler.post {
                        val cb = activeCompletion
                        activeCompletion = null
                        releasePlayerOnly()
                        cb?.invoke()
                    }
                }
                setOnErrorListener { _, what, extra ->
                    mainHandler.post {
                        activeCompletion = null
                        releasePlayerOnly()
                        onError("Audio playback error ($what/$extra)")
                    }
                    true
                }
                prepareAsync()
            }
            mediaPlayer = player
        } catch (e: Exception) {
            activeCompletion = null
            releasePlayerOnly()
            onError(e.message ?: "Unable to play generated audio")
        }
    }

    override fun pause() {
        runCatching {
            val mp = mediaPlayer
            if (mp != null && mp.isPlaying) {
                mp.pause()
            }
        }
    }

    override fun resume() {
        runCatching {
            val mp = mediaPlayer
            if (mp != null && !mp.isPlaying) {
                mp.start()
            }
        }
    }

    override fun stop() {
        activeCompletion = null
        releasePlayerOnly()
    }

    override fun setVolume(volume: Float) {
        val vol = volume.coerceIn(0f, 1f)
        runCatching { mediaPlayer?.setVolume(vol, vol) }
    }

    override fun release() {
        stop()
    }

    private fun releasePlayerOnly() {
        runCatching { mediaPlayer?.stop() }
        runCatching { mediaPlayer?.release() }
        mediaPlayer = null
    }
}

/**
 * Modular ElevenLabs Text-to-Speech Service:
 * - Validates API key against real ElevenLabs API (/v1/voices)
 * - Fetches available authorized voices
 * - Sanitizes Gemini responses via SpeechTextSanitizer
 * - Supports Hindi, English, and Hinglish via eleven_multilingual_v2
 * - Caches short-term non-sensitive speech audio
 * - Never exposes raw API keys and triggers graceful System TTS fallback on error
 */
class ElevenLabsTTSService(
    context: Context,
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build(),
    private val endpointProvider: ElevenLabsEndpointProvider = DirectElevenLabsEndpointProvider(),
    private val audioCache: ElevenLabsAudioCache = ElevenLabsAudioCache(context),
    private val player: AudioPlaybackController = AndroidMediaAudioPlaybackController()
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _diagnostics = MutableStateFlow(ElevenLabsDiagnostics())
    val diagnostics: StateFlow<ElevenLabsDiagnostics> = _diagnostics.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _isPaused = MutableStateFlow(false)
    val isPaused: StateFlow<Boolean> = _isPaused.asStateFlow()

    private val _canResume = MutableStateFlow(false)
    val canResume: StateFlow<Boolean> = _canResume.asStateFlow()

    private val _debugTrace = MutableStateFlow<List<VoiceDebugEvent>>(emptyList())
    val debugTrace: StateFlow<List<VoiceDebugEvent>> = _debugTrace.asStateFlow()

    private var activeSpeakJob: Job? = null

    fun refreshKeyPresenceOnly(hasApiKey: Boolean) {
        if (!hasApiKey) {
            _diagnostics.value = ElevenLabsDiagnostics(
                status = ElevenLabsConnectionStatus.NOT_CONFIGURED,
                statusMessage = "ElevenLabs API key not configured."
            )
        } else if (_diagnostics.value.status == ElevenLabsConnectionStatus.NOT_CONFIGURED) {
            _diagnostics.value = _diagnostics.value.copy(
                statusMessage = "Tap Test Connection to verify ElevenLabs."
            )
        }
    }

    suspend fun testConnection(apiKey: String): ElevenLabsDiagnostics {
        val cleanKey = Helpers.sanitizeKeyForMasking(apiKey)
        if (cleanKey.isBlank()) {
            val notConfigured = ElevenLabsDiagnostics(
                status = ElevenLabsConnectionStatus.NOT_CONFIGURED,
                statusMessage = "Please enter your ElevenLabs API key first."
            )
            _diagnostics.value = notConfigured
            return notConfigured
        }

        _diagnostics.value = _diagnostics.value.copy(
            status = ElevenLabsConnectionStatus.TESTING,
            statusMessage = "Testing ElevenLabs connection…"
        )

        return fetchVoicesInternal(cleanKey)
    }

    suspend fun fetchAvailableVoices(apiKey: String): ElevenLabsDiagnostics {
        val cleanKey = Helpers.sanitizeKeyForMasking(apiKey)
        if (cleanKey.isBlank()) {
            return _diagnostics.value
        }
        return fetchVoicesInternal(cleanKey)
    }

    private suspend fun fetchVoicesInternal(cleanKey: String): ElevenLabsDiagnostics {
        return withContext(Dispatchers.IO) {
            try {
                val request = endpointProvider.applyAuthHeaders(
                    Request.Builder()
                        .url(endpointProvider.voicesUrl())
                        .get(),
                    cleanKey
                ).build()

                httpClient.newCall(request).execute().use { response ->
                    val bodyText = response.body?.string().orEmpty()
                    if (response.isSuccessful) {
                        val voices = parseVoicesJson(bodyText)
                        val ok = ElevenLabsDiagnostics(
                            status = ElevenLabsConnectionStatus.CONNECTED,
                            statusMessage = "ElevenLabs Connected (${voices.size} voice(s) available)",
                            availableVoices = voices,
                            voicesLoadedFromApi = true,
                            lastErrorCategory = null
                        )
                        _diagnostics.value = ok
                        ok
                    } else {
                        val err = normalizeHttpError(response.code, bodyText)
                        val failed = _diagnostics.value.copy(
                            status = err.connectionStatus,
                            statusMessage = err.userMessage,
                            lastErrorCategory = err.category
                        )
                        _diagnostics.value = failed
                        failed
                    }
                }
            } catch (e: IOException) {
                val netErr = normalizeNetworkException(e)
                val failed = _diagnostics.value.copy(
                    status = netErr.connectionStatus,
                    statusMessage = netErr.userMessage,
                    lastErrorCategory = netErr.category
                )
                _diagnostics.value = failed
                failed
            } catch (e: Exception) {
                val failed = _diagnostics.value.copy(
                    status = ElevenLabsConnectionStatus.UNKNOWN_ERROR,
                    statusMessage = "ElevenLabs connection check failed.",
                    lastErrorCategory = ElevenLabsErrorCategory.UNKNOWN_ERROR
                )
                _diagnostics.value = failed
                failed
            }
        }
    }

    fun speak(
        rawText: String,
        apiKey: String,
        voiceId: String,
        voiceSettings: VoiceSettings,
        onPlaybackStarted: (() -> Unit)? = null,
        onFinished: (() -> Unit)? = null,
        onFallbackRequired: (ElevenLabsNormalizedError) -> Unit
    ) {
        activeSpeakJob?.cancel()
        stopAudioOnly()

        val cleanKey = Helpers.sanitizeKeyForMasking(apiKey)
        val cleanVoiceId = voiceId.trim()

        if (cleanKey.isBlank()) {
            onFallbackRequired(
                ElevenLabsNormalizedError(
                    category = ElevenLabsErrorCategory.NOT_CONFIGURED,
                    connectionStatus = ElevenLabsConnectionStatus.NOT_CONFIGURED,
                    userMessage = "ElevenLabs API key missing."
                )
            )
            return
        }

        if (cleanVoiceId.isBlank()) {
            onFallbackRequired(
                ElevenLabsNormalizedError(
                    category = ElevenLabsErrorCategory.INVALID_VOICE_ID,
                    connectionStatus = _diagnostics.value.status,
                    userMessage = "No ElevenLabs Voice ID selected."
                )
            )
            return
        }

        val sanitized = SpeechTextNormalizer.normalizeForSpeech(
            rawText = rawText,
            applyPronunciationAndPauseRules = voiceSettings.speechNormalizerEnabled
        )
        recordTrace("Speech sanitized")
        if (sanitized.isBlank()) {
            onFinished?.invoke()
            return
        }

        val detected = LanguageDetector.detect(
            text = sanitized,
            preferredSetting = voiceSettings.language,
            preferredLanguageTag = voiceSettings.preferredLanguageTag
        )
        val modelId = selectModelForLanguage(detected.speechLanguage)

        activeSpeakJob = scope.launch {
            recordTrace("Language detected (${detected.displayName})")
            recordTrace("TTS request started")
            val cached = withContext(Dispatchers.IO) {
                audioCache.getCachedAudioFile(
                    rawText = rawText,
                    sanitizedText = sanitized,
                    voiceId = cleanVoiceId,
                    modelId = modelId,
                    voiceSettings = voiceSettings
                )
            }

            if (cached != null) {
                recordTrace("TTS completed (cache)")
                playAudioFile(
                    file = cached,
                    volume = voiceSettings.volume,
                    onPlaybackStarted = onPlaybackStarted,
                    onFinished = onFinished,
                    onFallbackRequired = onFallbackRequired
                )
                return@launch
            }

            val result = withContext(Dispatchers.IO) {
                requestSpeechAudio(
                    rawText = rawText,
                    sanitizedText = sanitized,
                    apiKey = cleanKey,
                    voiceId = cleanVoiceId,
                    modelId = modelId,
                    detectedLanguage = detected,
                    voiceSettings = voiceSettings
                )
            }

            when (result) {
                is TtsAudioOutcome.Success -> {
                    recordTrace("TTS completed")
                    playAudioFile(
                        file = result.audioFile,
                        volume = voiceSettings.volume,
                        onPlaybackStarted = onPlaybackStarted,
                        onFinished = onFinished,
                        onFallbackRequired = onFallbackRequired
                    )
                }

                is TtsAudioOutcome.Failure -> {
                    _diagnostics.value = _diagnostics.value.copy(
                        lastErrorCategory = result.error.category,
                        status = if (result.error.connectionStatus != ElevenLabsConnectionStatus.CONNECTED) {
                            result.error.connectionStatus
                        } else _diagnostics.value.status,
                        statusMessage = result.error.userMessage
                    )
                    onFallbackRequired(result.error)
                }
            }
        }
    }

    private fun playAudioFile(
        file: File,
        volume: Float,
        onPlaybackStarted: (() -> Unit)?,
        onFinished: (() -> Unit)?,
        onFallbackRequired: (ElevenLabsNormalizedError) -> Unit
    ) {
        player.playFile(
            file = file,
            volume = volume,
            onStarted = {
                _isSpeaking.value = true
                _isPaused.value = false
                _canResume.value = false
                recordTrace("Audio playback started")
                onPlaybackStarted?.invoke()
            },
            onCompleted = {
                _isSpeaking.value = false
                _isPaused.value = false
                _canResume.value = false
                onFinished?.invoke()
            },
            onError = { errMsg ->
                _isSpeaking.value = false
                _isPaused.value = false
                _canResume.value = false
                onFallbackRequired(
                    ElevenLabsNormalizedError(
                        category = ElevenLabsErrorCategory.UNKNOWN_ERROR,
                        connectionStatus = _diagnostics.value.status,
                        userMessage = errMsg
                    )
                )
            }
        )
    }

    private fun requestSpeechAudio(
        rawText: String,
        sanitizedText: String,
        apiKey: String,
        voiceId: String,
        modelId: String,
        detectedLanguage: LanguageDetectionResult,
        voiceSettings: VoiceSettings
    ): TtsAudioOutcome {
        return try {
            val payload = JSONObject().apply {
                put("text", sanitizedText)
                put("model_id", modelId)
                if (!detectedLanguage.elevenLabsLanguageCode.isNullOrBlank()) {
                    put("language_code", detectedLanguage.elevenLabsLanguageCode)
                }
                put(
                    "voice_settings",
                    JSONObject().apply {
                        put("stability", voiceSettings.elevenLabsStability.toDouble())
                        put("similarity_boost", voiceSettings.elevenLabsSimilarity.toDouble())
                        put("style", voiceSettings.elevenLabsStyle.toDouble())
                        put("use_speaker_boost", true)
                        put("speed", voiceSettings.speechSpeed.coerceIn(0.7f, 1.2f).toDouble())
                    }
                )
            }

            val request = endpointProvider.applyAuthHeaders(
                Request.Builder()
                    .url(endpointProvider.textToSpeechUrl(voiceId))
                    .addHeader("Accept", "audio/mpeg")
                    .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType())),
                apiKey
            ).build()

            httpClient.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val bytes = response.body?.bytes() ?: ByteArray(0)
                    if (bytes.isEmpty()) {
                        return TtsAudioOutcome.Failure(
                            ElevenLabsNormalizedError(
                                ElevenLabsErrorCategory.SERVER_ERROR,
                                ElevenLabsConnectionStatus.SERVER_ERROR,
                                "ElevenLabs returned empty audio."
                            )
                        )
                    }
                    val file = audioCache.putCachedAudio(
                        rawText = rawText,
                        sanitizedText = sanitizedText,
                        voiceId = voiceId,
                        modelId = modelId,
                        voiceSettings = voiceSettings,
                        audioBytes = bytes
                    ) ?: audioCache.createTransientTempFile(bytes)
                    TtsAudioOutcome.Success(file)
                } else {
                    val errBody = response.body?.string().orEmpty()
                    TtsAudioOutcome.Failure(normalizeHttpError(response.code, errBody))
                }
            }
        } catch (e: IOException) {
            TtsAudioOutcome.Failure(normalizeNetworkException(e))
        } catch (_: Exception) {
            TtsAudioOutcome.Failure(
                ElevenLabsNormalizedError(
                    ElevenLabsErrorCategory.UNKNOWN_ERROR,
                    ElevenLabsConnectionStatus.UNKNOWN_ERROR,
                    "ElevenLabs request could not complete."
                )
            )
        }
    }

    fun pause() {
        if (!_isSpeaking.value) return
        player.pause()
        _isSpeaking.value = false
        _isPaused.value = true
        _canResume.value = true
    }

    fun resume() {
        if (!_isPaused.value) return
        player.resume()
        _isPaused.value = false
        _canResume.value = false
        _isSpeaking.value = true
    }

    fun stop() {
        activeSpeakJob?.cancel()
        activeSpeakJob = null
        stopAudioOnly()
    }

    fun setVolume(volume: Float) {
        player.setVolume(volume)
    }

    fun release() {
        stop()
        player.release()
    }

    private fun stopAudioOnly() {
        player.stop()
        _isSpeaking.value = false
        _isPaused.value = false
        _canResume.value = false
    }

    fun selectModelForLanguage(detectedLanguage: DetectedSpeechLanguage): String {
        return when (detectedLanguage) {
            DetectedSpeechLanguage.HINDI,
            DetectedSpeechLanguage.HINGLISH,
            DetectedSpeechLanguage.ENGLISH -> "eleven_multilingual_v2"
        }
    }

    fun normalizeHttpError(httpCode: Int, responseBody: String): ElevenLabsNormalizedError {
        val safeBody = Helpers.redactSensitiveKeys(responseBody).lowercase()
        return when {
            httpCode == 401 -> ElevenLabsNormalizedError(
                ElevenLabsErrorCategory.INVALID_API_KEY,
                ElevenLabsConnectionStatus.INVALID_API_KEY,
                "Invalid ElevenLabs API key. Please check and update your key."
            )
            httpCode == 402 || safeBody.contains("quota_exceeded") || safeBody.contains("character limit") ->
                ElevenLabsNormalizedError(
                    ElevenLabsErrorCategory.QUOTA_EXCEEDED,
                    ElevenLabsConnectionStatus.QUOTA_EXCEEDED,
                    "ElevenLabs character quota exceeded."
                )
            httpCode == 404 || safeBody.contains("voice_not_found") ->
                ElevenLabsNormalizedError(
                    ElevenLabsErrorCategory.INVALID_VOICE_ID,
                    ElevenLabsConnectionStatus.CONNECTED,
                    "Invalid or unavailable ElevenLabs Voice ID."
                )
            httpCode == 429 || safeBody.contains("rate_limit") ->
                ElevenLabsNormalizedError(
                    ElevenLabsErrorCategory.RATE_LIMITED,
                    ElevenLabsConnectionStatus.RATE_LIMITED,
                    "ElevenLabs rate limit reached. Please wait a moment."
                )
            (httpCode == 400 || httpCode == 422) &&
                (safeBody.contains("language") || safeBody.contains("model")) ->
                ElevenLabsNormalizedError(
                    ElevenLabsErrorCategory.UNSUPPORTED_LANGUAGE,
                    ElevenLabsConnectionStatus.CONNECTED,
                    "Selected ElevenLabs voice/model does not support this language."
                )
            httpCode >= 500 ->
                ElevenLabsNormalizedError(
                    ElevenLabsErrorCategory.SERVER_ERROR,
                    ElevenLabsConnectionStatus.SERVER_ERROR,
                    "ElevenLabs service temporarily unavailable."
                )
            else ->
                ElevenLabsNormalizedError(
                    ElevenLabsErrorCategory.UNKNOWN_ERROR,
                    ElevenLabsConnectionStatus.UNKNOWN_ERROR,
                    "ElevenLabs request failed (HTTP $httpCode)."
                )
        }
    }

    private fun normalizeNetworkException(e: IOException): ElevenLabsNormalizedError {
        val msg = when (e) {
            is UnknownHostException, is ConnectException -> "Network error. Check internet connection."
            is SocketTimeoutException -> "ElevenLabs request timed out."
            else -> "Network connection error while reaching ElevenLabs."
        }
        return ElevenLabsNormalizedError(
            category = ElevenLabsErrorCategory.NETWORK_ERROR,
            connectionStatus = ElevenLabsConnectionStatus.NETWORK_ERROR,
            userMessage = msg
        )
    }

    private fun parseVoicesJson(jsonStr: String): List<ElevenLabsVoiceProfile> {
        return try {
            val root = JSONObject(jsonStr)
            val arr = root.optJSONArray("voices") ?: return emptyList()
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("voice_id", "").trim()
                    val name = obj.optString("name", "").trim()
                    if (id.isNotBlank() && name.isNotBlank()) {
                        val labels = obj.optJSONObject("labels")
                        add(
                            ElevenLabsVoiceProfile(
                                voiceId = id,
                                name = name,
                                category = obj.optString("category", "custom"),
                                accent = labels?.optString("accent", "").orEmpty(),
                                description = labels?.optString("description", "").orEmpty(),
                                previewUrl = obj.optString("preview_url", "").ifBlank { null }
                            )
                        )
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun recordPipelineEvent(stage: String) {
        recordTrace(stage)
    }

    private fun recordTrace(stage: String) {
        _debugTrace.value = (_debugTrace.value + VoiceDebugEvent(stage = stage)).takeLast(25)
    }

    private sealed interface TtsAudioOutcome {
        data class Success(val audioFile: File) : TtsAudioOutcome
        data class Failure(val error: ElevenLabsNormalizedError) : TtsAudioOutcome
    }

    companion object {
        const val PREVIEW_SAMPLE_TEXT = "Hi Avinash, main Mikasa hoon. Kaise ho?"
    }
}
