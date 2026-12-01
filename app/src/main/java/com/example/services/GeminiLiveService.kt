package com.example.services

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import androidx.core.content.ContextCompat
import com.example.types.GeminiLiveStatus
import com.example.types.MikasaVoiceProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString.Companion.decodeBase64
import okio.ByteString.Companion.toByteString
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlin.math.abs

sealed interface GeminiLiveEvent {
    data object SetupComplete : GeminiLiveEvent
    data class ServerUpdate(
        val audioChunks: List<ByteArray> = emptyList(),
        val inputTranscript: String? = null,
        val outputTranscript: String? = null,
        val interrupted: Boolean = false,
        val turnComplete: Boolean = false
    ) : GeminiLiveEvent
}

/**
 * Bidirectional Gemini Live Voice client using the Multimodal Live WebSocket API
 * (`BidiGenerateContent`) with 16kHz PCM mic capture and 24kHz PCM playback.
 * Falls back cleanly to on-device SpeechRecognition + Android TTS whenever offline or unavailable.
 */
class GeminiLiveService(
    private val context: Context,
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.SECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _status = MutableStateFlow(GeminiLiveStatus.IDLE)
    val status: StateFlow<GeminiLiveStatus> = _status.asStateFlow()

    private val _detailMessage = MutableStateFlow("")
    val detailMessage: StateFlow<String> = _detailMessage.asStateFlow()

    private val _liveInputTranscript = MutableStateFlow("")
    val liveInputTranscript: StateFlow<String> = _liveInputTranscript.asStateFlow()

    private val _liveOutputTranscript = MutableStateFlow("")
    val liveOutputTranscript: StateFlow<String> = _liveOutputTranscript.asStateFlow()

    private val _audioAmplitude = MutableStateFlow(0f)
    val audioAmplitude: StateFlow<Float> = _audioAmplitude.asStateFlow()

    private var webSocket: WebSocket? = null
    private var audioRecord: AudioRecord? = null
    private var audioTrack: AudioTrack? = null
    private var echoCanceler: AcousticEchoCanceler? = null
    private var captureJob: Job? = null
    private var setupCompleted = false
    private var activeFallbackAttempted = false

    fun isActive(): Boolean {
        return _status.value == GeminiLiveStatus.CONNECTING ||
            _status.value == GeminiLiveStatus.CONNECTED ||
            _status.value == GeminiLiveStatus.LISTENING ||
            _status.value == GeminiLiveStatus.SPEAKING
    }

    fun startSession(
        apiKey: String,
        voiceProfile: MikasaVoiceProfile,
        systemInstruction: String,
        onTranscriptPair: ((userText: String, assistantText: String) -> Unit)? = null,
        onFallbackRequired: (String) -> Unit = {}
    ) {
        val cleanKey = GeminiKeyManager.sanitizeApiKey(apiKey)
        if (cleanKey.isBlank()) {
            val msg = "Gemini API key missing for Gemini Live; using on-device voice."
            _status.value = GeminiLiveStatus.ERROR
            _detailMessage.value = msg
            onFallbackRequired(msg)
            return
        }

        val micGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!micGranted) {
            val msg = "Microphone permission required for Gemini Live."
            _status.value = GeminiLiveStatus.ERROR
            _detailMessage.value = msg
            onFallbackRequired(msg)
            return
        }

        stopSession()
        activeFallbackAttempted = false
        connectWebSocket(
            apiKey = cleanKey,
            model = PRIMARY_LIVE_MODEL,
            voiceProfile = voiceProfile,
            systemInstruction = systemInstruction,
            onTranscriptPair = onTranscriptPair,
            onFallbackRequired = onFallbackRequired
        )
    }

    private fun connectWebSocket(
        apiKey: String,
        model: String,
        voiceProfile: MikasaVoiceProfile,
        systemInstruction: String,
        onTranscriptPair: ((String, String) -> Unit)?,
        onFallbackRequired: (String) -> Unit
    ) {
        setupCompleted = false
        _status.value = GeminiLiveStatus.CONNECTING
        _detailMessage.value = "Connecting to Gemini Live…"
        _liveInputTranscript.value = ""
        _liveOutputTranscript.value = ""

        val request = Request.Builder()
            .url(buildBidiUrl(apiKey))
            .build()

        val outputBuffer = StringBuilder()
        val inputBuffer = StringBuilder()

        webSocket = httpClient.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(ws: WebSocket, response: Response) {
                if (ws !== webSocket) return
                val setupPayload = buildSetupPayload(
                    model = model,
                    voiceProfile = voiceProfile,
                    systemInstruction = systemInstruction
                )
                ws.send(setupPayload.toString())
            }

            override fun onMessage(ws: WebSocket, text: String) {
                if (ws !== webSocket) return
                when (val event = parseServerEvent(text)) {
                    is GeminiLiveEvent.SetupComplete -> {
                        setupCompleted = true
                        _status.value = GeminiLiveStatus.LISTENING
                        _detailMessage.value = "Gemini Live connected (${voiceProfile.title})"
                        startAudioPipeline(ws) { err ->
                            stopSession()
                            _status.value = GeminiLiveStatus.ERROR
                            _detailMessage.value = err
                            onFallbackRequired(err)
                        }
                    }

                    is GeminiLiveEvent.ServerUpdate -> {
                        if (event.interrupted) {
                            flushOutputAudio()
                            _audioAmplitude.value = 0f
                            _status.value = GeminiLiveStatus.LISTENING
                        }
                        event.inputTranscript?.takeIf { it.isNotBlank() }?.let { chunk ->
                            inputBuffer.append(chunk)
                            _liveInputTranscript.value = inputBuffer.toString().trim()
                        }
                        event.outputTranscript?.takeIf { it.isNotBlank() }?.let { chunk ->
                            outputBuffer.append(chunk)
                            _liveOutputTranscript.value = outputBuffer.toString().trim()
                        }
                        if (event.audioChunks.isNotEmpty()) {
                            _status.value = GeminiLiveStatus.SPEAKING
                            event.audioChunks.forEach { pcm ->
                                playOutputPcm(pcm)
                            }
                        }
                        if (event.turnComplete) {
                            val uText = inputBuffer.toString().trim()
                            val aText = outputBuffer.toString().trim()
                            if (uText.isNotBlank() || aText.isNotBlank()) {
                                onTranscriptPair?.invoke(uText, aText)
                            }
                            inputBuffer.clear()
                            outputBuffer.clear()
                            if (isActive()) {
                                _audioAmplitude.value = 0.08f
                                _status.value = GeminiLiveStatus.LISTENING
                            }
                        }
                    }

                    null -> Unit
                }
            }

            override fun onClosing(ws: WebSocket, code: Int, reason: String) {
                if (ws !== webSocket) return
                if (!setupCompleted && !activeFallbackAttempted && model == PRIMARY_LIVE_MODEL) {
                    activeFallbackAttempted = true
                    ws.close(1000, null)
                    connectWebSocket(
                        apiKey = apiKey,
                        model = FALLBACK_LIVE_MODEL,
                        voiceProfile = voiceProfile,
                        systemInstruction = systemInstruction,
                        onTranscriptPair = onTranscriptPair,
                        onFallbackRequired = onFallbackRequired
                    )
                    return
                }
                if (_status.value != GeminiLiveStatus.IDLE) {
                    stopAudioHardwareOnly()
                    _audioAmplitude.value = 0f
                    _status.value = GeminiLiveStatus.IDLE
                    _detailMessage.value = reason.ifBlank { "Gemini Live ended" }
                }
            }

            override fun onFailure(ws: WebSocket, t: Throwable, response: Response?) {
                if (ws !== webSocket) return
                if (!setupCompleted && !activeFallbackAttempted && model == PRIMARY_LIVE_MODEL) {
                    activeFallbackAttempted = true
                    connectWebSocket(
                        apiKey = apiKey,
                        model = FALLBACK_LIVE_MODEL,
                        voiceProfile = voiceProfile,
                        systemInstruction = systemInstruction,
                        onTranscriptPair = onTranscriptPair,
                        onFallbackRequired = onFallbackRequired
                    )
                    return
                }
                stopSession()
                val msg = "Gemini Live unavailable (${t.message ?: "network error"}). Using on-device voice."
                _status.value = GeminiLiveStatus.ERROR
                _detailMessage.value = msg
                onFallbackRequired(msg)
            }
        })
    }

    fun sendTextTurn(text: String) {
        val clean = text.trim()
        if (clean.isBlank()) return
        val ws = webSocket ?: return
        val payload = JSONObject().apply {
            put(
                "clientContent",
                JSONObject().apply {
                    put(
                        "turns",
                        JSONArray().put(
                            JSONObject().apply {
                                put("role", "user")
                                put("parts", JSONArray().put(JSONObject().put("text", clean)))
                            }
                        )
                    )
                    put("turnComplete", true)
                }
            )
        }
        runCatching { ws.send(payload.toString()) }
    }

    fun interruptCurrentOutput() {
        flushOutputAudio()
        _audioAmplitude.value = 0f
        if (isActive()) {
            _status.value = GeminiLiveStatus.LISTENING
        }
    }

    fun stopSession() {
        captureJob?.cancel()
        captureJob = null
        val oldSocket = webSocket
        webSocket = null
        runCatching { oldSocket?.close(1000, "User stopped") }
        setupCompleted = false
        stopAudioHardwareOnly()
        _audioAmplitude.value = 0f
        _status.value = GeminiLiveStatus.IDLE
    }

    fun release() {
        stopSession()
    }

    @SuppressLint("MissingPermission")
    private fun startAudioPipeline(ws: WebSocket, onError: (String) -> Unit) {
        val minInputBuf = AudioRecord.getMinBufferSize(
            INPUT_SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(3200)

        val minOutputBuf = AudioTrack.getMinBufferSize(
            OUTPUT_SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4800)

        try {
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(OUTPUT_SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(minOutputBuf * 2)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
            track.play()
            audioTrack = track

            val recorder = AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                INPUT_SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minInputBuf * 2
            )
            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                recorder.release()
                onError("Microphone hardware busy; switched to on-device voice.")
                return
            }
            if (AcousticEchoCanceler.isAvailable()) {
                runCatching {
                    echoCanceler = AcousticEchoCanceler.create(recorder.audioSessionId)?.apply {
                        enabled = true
                    }
                }
            }
            recorder.startRecording()
            audioRecord = recorder

            captureJob?.cancel()
            captureJob = scope.launch {
                val buffer = ByteArray(3200) // ~100ms at 16kHz 16-bit mono
                while (isActive && setupCompleted) {
                    val read = runCatching { recorder.read(buffer, 0, buffer.size) }.getOrDefault(-1)
                    if (read > 0) {
                        val slice = if (read == buffer.size) buffer else buffer.copyOf(read)
                        if (_status.value != GeminiLiveStatus.SPEAKING) {
                            _audioAmplitude.value = computeNormalizedAmplitude(slice)
                        }
                        val frame = buildAudioInputPayload(slice)
                        val sent = runCatching { ws.send(frame.toString()) }.getOrDefault(false)
                        if (!sent) break
                    }
                }
            }
        } catch (t: Throwable) {
            onError("Audio pipeline unavailable (${t.message ?: "error"}); switched to on-device voice.")
        }
    }

    private fun playOutputPcm(pcmBytes: ByteArray) {
        val track = audioTrack ?: return
        _audioAmplitude.value = computeNormalizedAmplitude(pcmBytes)
        runCatching {
            if (track.playState != AudioTrack.PLAYSTATE_PLAYING) {
                track.play()
            }
            track.write(pcmBytes, 0, pcmBytes.size)
        }
    }

    private fun flushOutputAudio() {
        runCatching {
            audioTrack?.pause()
            audioTrack?.flush()
            audioTrack?.play()
        }
    }

    private fun stopAudioHardwareOnly() {
        runCatching {
            echoCanceler?.release()
        }
        echoCanceler = null
        runCatching {
            audioRecord?.stop()
            audioRecord?.release()
        }
        audioRecord = null
        runCatching {
            audioTrack?.pause()
            audioTrack?.flush()
            audioTrack?.stop()
            audioTrack?.release()
        }
        audioTrack = null
    }

    companion object {
        const val PRIMARY_LIVE_MODEL = "models/gemini-2.5-flash-native-audio-preview-12-2025"
        const val FALLBACK_LIVE_MODEL = "models/gemini-2.0-flash-live-001"
        private const val INPUT_SAMPLE_RATE = 16000
        private const val OUTPUT_SAMPLE_RATE = 24000

        internal fun computeNormalizedAmplitude(pcm16Le: ByteArray): Float {
            if (pcm16Le.size < 2) return 0f
            var sum = 0L
            var count = 0
            var i = 0
            while (i + 1 < pcm16Le.size) {
                val sample = (pcm16Le[i].toInt() and 0xFF) or (pcm16Le[i + 1].toInt() shl 8)
                val signed = sample.toShort().toInt()
                sum += abs(signed)
                count++
                i += 2
            }
            if (count == 0) return 0f
            val avg = sum.toFloat() / count
            return (avg / 6500f).coerceIn(0f, 1f)
        }

        fun buildBidiUrl(apiKey: String): String {
            val clean = GeminiKeyManager.sanitizeApiKey(apiKey)
            return "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent?key=$clean"
        }

        fun buildSetupPayload(
            model: String = PRIMARY_LIVE_MODEL,
            voiceProfile: MikasaVoiceProfile = MikasaVoiceProfile.SOFT_GIRLFRIEND,
            systemInstruction: String = ""
        ): JSONObject {
            return JSONObject().apply {
                put(
                    "setup",
                    JSONObject().apply {
                        put("model", model)
                        put(
                            "generationConfig",
                            JSONObject().apply {
                                put("responseModalities", JSONArray().put("AUDIO"))
                                put(
                                    "speechConfig",
                                    JSONObject().apply {
                                        put(
                                            "voiceConfig",
                                            JSONObject().apply {
                                                put(
                                                    "prebuiltVoiceConfig",
                                                    JSONObject().put("voiceName", voiceProfile.liveVoiceName)
                                                )
                                            }
                                        )
                                    }
                                )
                            }
                        )
                        if (systemInstruction.isNotBlank()) {
                            put(
                                "systemInstruction",
                                JSONObject().apply {
                                    put("parts", JSONArray().put(JSONObject().put("text", systemInstruction)))
                                }
                            )
                        }
                        put("inputAudioTranscription", JSONObject())
                        put("outputAudioTranscription", JSONObject())
                    }
                )
            }
        }

        fun buildAudioInputPayload(pcmBytes: ByteArray): JSONObject {
            val base64 = pcmBytes.toByteString(0, pcmBytes.size).base64()
            return JSONObject().apply {
                put(
                    "realtimeInput",
                    JSONObject().apply {
                        put(
                            "mediaChunks",
                            JSONArray().put(
                                JSONObject().apply {
                                    put("mimeType", "audio/pcm;rate=16000")
                                    put("data", base64)
                                }
                            )
                        )
                    }
                )
            }
        }

        fun parseServerEvent(rawJson: String): GeminiLiveEvent? {
            return runCatching {
                val root = JSONObject(rawJson)
                if (root.has("setupComplete")) {
                    return@runCatching GeminiLiveEvent.SetupComplete
                }
                val sc = root.optJSONObject("serverContent") ?: return@runCatching null
                val interrupted = sc.optBoolean("interrupted", false)
                val turnComplete = sc.optBoolean("turnComplete", false)
                val inputTx = sc.optJSONObject("inputTranscription")?.optString("text", "")?.ifBlank { null }
                val outputTx = sc.optJSONObject("outputTranscription")?.optString("text", "")?.ifBlank { null }

                val audioChunks = mutableListOf<ByteArray>()
                val parts = sc.optJSONObject("modelTurn")?.optJSONArray("parts")
                if (parts != null) {
                    for (i in 0 until parts.length()) {
                        val inline = parts.optJSONObject(i)?.optJSONObject("inlineData") ?: continue
                        val mime = inline.optString("mimeType", "").lowercase()
                        val dataB64 = inline.optString("data", "")
                        if (mime.startsWith("audio/") && dataB64.isNotBlank()) {
                            val bytes = dataB64.decodeBase64()?.toByteArray()
                            if (bytes != null && bytes.isNotEmpty()) {
                                audioChunks.add(bytes)
                            }
                        }
                    }
                }

                GeminiLiveEvent.ServerUpdate(
                    audioChunks = audioChunks,
                    inputTranscript = inputTx,
                    outputTranscript = outputTx,
                    interrupted = interrupted,
                    turnComplete = turnComplete
                )
            }.getOrNull()
        }
    }
}
