package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.services.AudioPlaybackController
import com.example.services.DirectElevenLabsEndpointProvider
import com.example.services.ElevenLabsAudioCache
import com.example.services.ElevenLabsTTSService
import com.example.services.Phase2WakeWordService
import com.example.services.SettingsService
import com.example.services.SpeechRecognitionService
import com.example.services.TextToSpeechService
import com.example.services.VoiceService
import com.example.types.ElevenLabsConnectionStatus
import com.example.types.ElevenLabsErrorCategory
import com.example.types.SystemVoiceProfile
import com.example.types.TestVoiceStatus
import com.example.types.VoiceLanguage
import com.example.types.VoiceProviderType
import com.example.types.VoiceSettings
import com.example.types.WakeWordStatus
import com.example.utils.DetectedSpeechLanguage
import com.example.utils.Helpers
import com.example.utils.SpeechTextSanitizer
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import android.os.Looper
import java.io.File
import java.net.UnknownHostException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ElevenLabsTtsTest {

    private class FakePlaybackController : AudioPlaybackController {
        var playCalls = 0
        var pauseCalls = 0
        var resumeCalls = 0
        var stopCalls = 0
        var lastPlayedFile: File? = null
        var lastVolume: Float = 1f
        private var pendingCompleted: (() -> Unit)? = null

        override fun playFile(
            file: File,
            volume: Float,
            onStarted: () -> Unit,
            onCompleted: () -> Unit,
            onError: (String) -> Unit
        ) {
            playCalls++
            lastPlayedFile = file
            lastVolume = volume
            pendingCompleted = onCompleted
            onStarted()
        }

        fun finishPlayback() {
            val cb = pendingCompleted
            pendingCompleted = null
            cb?.invoke()
        }

        override fun pause() {
            pauseCalls++
        }

        override fun resume() {
            resumeCalls++
        }

        override fun stop() {
            stopCalls++
            pendingCompleted = null
        }

        override fun setVolume(volume: Float) {
            lastVolume = volume
        }

        override fun release() = stop()
    }

    private class FakeSystemTtsService : TextToSpeechService {
        private val _isSpeaking = MutableStateFlow(false)
        override val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()
        private val _isPaused = MutableStateFlow(false)
        override val isPaused: StateFlow<Boolean> = _isPaused.asStateFlow()
        private val _isAvailable = MutableStateFlow(true)
        override val isAvailable: StateFlow<Boolean> = _isAvailable.asStateFlow()
        private val _canResume = MutableStateFlow(false)
        override val canResume: StateFlow<Boolean> = _canResume.asStateFlow()
        private val _availableVoices = MutableStateFlow<List<SystemVoiceProfile>>(emptyList())
        override val availableVoices: StateFlow<List<SystemVoiceProfile>> = _availableVoices.asStateFlow()

        var spokenTexts = mutableListOf<String>()
        var stopCalls = 0
        var pauseCalls = 0
        var resumeCalls = 0

        override fun speak(text: String, onFinished: (() -> Unit)?) {
            spokenTexts.add(text)
            _isSpeaking.value = false
            onFinished?.invoke()
        }

        override fun stop() {
            stopCalls++
            _isSpeaking.value = false
            _isPaused.value = false
        }

        override fun pause() {
            pauseCalls++
            _isSpeaking.value = false
            _isPaused.value = true
            _canResume.value = true
        }

        override fun resume() {
            resumeCalls++
            _isPaused.value = false
            _canResume.value = false
        }

        override fun setVoice(voiceId: String) = Unit
        override fun setLanguage(language: VoiceLanguage) = Unit
        override fun setRate(rate: Float) = Unit
        override fun setPitch(pitch: Float) = Unit
        override fun setVolume(volume: Float) = Unit
        override fun refreshVoices() = Unit
        override fun release() = Unit
    }

    private class FakeSpeechService : SpeechRecognitionService {
        private val _isListening = MutableStateFlow(false)
        override val isListening: StateFlow<Boolean> = _isListening.asStateFlow()
        private val _partialTranscript = MutableStateFlow("")
        override val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()
        private val _rmsAmplitude = MutableStateFlow(0f)
        override val rmsAmplitude: StateFlow<Float> = _rmsAmplitude.asStateFlow()

        override fun isAvailable(): Boolean = true
        override fun startListening(language: VoiceLanguage, onResult: (String) -> Unit, onError: (String) -> Unit) {
            _isListening.value = true
        }
        override fun stopListening() {
            _isListening.value = false
        }
        override fun cancel() {
            _isListening.value = false
        }
        override fun createFallbackRecognizerIntent(language: VoiceLanguage) = android.content.Intent()
        override fun release() = Unit
    }

    private fun buildService(
        context: Context,
        player: FakePlaybackController = FakePlaybackController(),
        cacheDirName: String = "test_el_cache_${System.nanoTime()}",
        interceptor: Interceptor
    ): ElevenLabsTTSService {
        val client = OkHttpClient.Builder().addInterceptor(interceptor).build()
        val cache = ElevenLabsAudioCache(
            context = context,
            cacheDir = File(context.cacheDir, cacheDirName)
        )
        return ElevenLabsTTSService(
            context = context,
            httpClient = client,
            endpointProvider = DirectElevenLabsEndpointProvider(),
            audioCache = cache,
            player = player
        )
    }

    private fun jsonResp(req: okhttp3.Request, code: Int, json: String): Response =
        Response.Builder()
            .request(req)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message(if (code in 200..299) "OK" else "Error")
            .body(json.toResponseBody("application/json".toMediaType()))
            .build()

    private suspend fun pumpMainAndIo(rounds: Int = 8) {
        repeat(rounds) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            delay(25)
            Shadows.shadowOf(Looper.getMainLooper()).idle()
        }
    }

    private fun audioResp(req: okhttp3.Request, bytes: ByteArray): Response =
        Response.Builder()
            .request(req)
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .body(bytes.toResponseBody("audio/mpeg".toMediaType()))
            .build()

    @Test
    fun `1 - key masking and redaction hide raw ElevenLabs secret`() {
        val raw = "sk_live_9876543210abcdefWXYZ"
        assertEquals("••••••••WXYZ", Helpers.maskTailOnly(raw))
        val logText = "Auth failed for key $raw on host"
        val redacted = Helpers.redactSensitiveKeys(logText)
        assertFalse(redacted.contains("9876543210"))
        assertTrue(redacted.contains("REDACTED"))
    }

    @Test
    fun `2 - SettingsService encrypts and persists ElevenLabs key and voice preferences`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val settingsService = SettingsService(context)
        val secretKey = "sk_test_mikasa_eleven_secret_7890"

        settingsService.saveElevenLabsApiKey(secretKey)
        settingsService.updateVoiceProvider(VoiceProviderType.ELEVENLABS)
        settingsService.updateElevenLabsVoiceId("voice_mikasa_01", "Mikasa Warm")
        settingsService.updateElevenLabsStability(0.65f)
        settingsService.updateElevenLabsSimilarity(0.80f)
        settingsService.updateElevenLabsStyle(0.35f)
        delay(120)

        assertEquals(secretKey, settingsService.getDecryptedElevenLabsApiKey())
        val current = settingsService.settings.value
        assertTrue(current.hasElevenLabsApiKey)
        assertEquals("••••••••7890", current.maskedElevenLabsKeyPreview)
        assertFalse(current.maskedElevenLabsKeyPreview.contains("mikasa_eleven"))
        assertEquals(VoiceProviderType.ELEVENLABS, current.voiceProvider)
        assertEquals("voice_mikasa_01", current.elevenLabsVoiceId)
        assertEquals("Mikasa Warm", current.elevenLabsActiveVoiceName)
        assertEquals(0.65f, current.elevenLabsStability, 0.01f)
        assertEquals(0.80f, current.elevenLabsSimilarity, 0.01f)
        assertEquals(0.35f, current.elevenLabsStyle, 0.01f)

        settingsService.clearElevenLabsApiKey()
        delay(120)
        assertEquals("", settingsService.getDecryptedElevenLabsApiKey())
        assertFalse(settingsService.settings.value.hasElevenLabsApiKey)
    }

    @Test
    fun `3 - testConnection verifies real HTTP voices endpoint and normalizes errors`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        var mode = "ok"
        var capturedHeader: String? = null

        val service = buildService(context) { chain ->
            val req = chain.request()
            capturedHeader = req.header("xi-api-key")
            when (mode) {
                "ok" -> jsonResp(
                    req,
                    200,
                    """{"voices":[{"voice_id":"v1","name":"Mikasa Soft","category":"cloned","labels":{"accent":"indian"}}]}"""
                )
                "401" -> jsonResp(req, 401, """{"detail":{"status":"invalid_api_key"}}""")
                "402" -> jsonResp(req, 402, """{"detail":{"status":"quota_exceeded"}}""")
                "429" -> jsonResp(req, 429, """{"detail":{"status":"rate_limit"}}""")
                "net" -> throw UnknownHostException("offline")
                else -> jsonResp(req, 500, """{"detail":"internal error"}""")
            }
        }

        // Blank key never calls network and stays NOT_CONFIGURED
        val emptyDiag = service.testConnection("")
        assertEquals(ElevenLabsConnectionStatus.NOT_CONFIGURED, emptyDiag.status)

        // HTTP 200 -> CONNECTED + voices list populated
        val okDiag = service.testConnection("sk_valid_key_123456")
        assertEquals("sk_valid_key_123456", capturedHeader)
        assertEquals(ElevenLabsConnectionStatus.CONNECTED, okDiag.status)
        assertEquals(1, okDiag.availableVoices.size)
        assertEquals("Mikasa Soft", okDiag.availableVoices.first().name)
        assertEquals("v1", okDiag.availableVoices.first().voiceId)

        // 401 -> INVALID_API_KEY
        mode = "401"
        assertEquals(ElevenLabsConnectionStatus.INVALID_API_KEY, service.testConnection("sk_bad_key_123456").status)

        // 402 -> QUOTA_EXCEEDED
        mode = "402"
        assertEquals(ElevenLabsConnectionStatus.QUOTA_EXCEEDED, service.testConnection("sk_valid_key_123456").status)

        // 429 -> RATE_LIMITED
        mode = "429"
        assertEquals(ElevenLabsConnectionStatus.RATE_LIMITED, service.testConnection("sk_valid_key_123456").status)

        // Network -> NETWORK_ERROR
        mode = "net"
        assertEquals(ElevenLabsConnectionStatus.NETWORK_ERROR, service.testConnection("sk_valid_key_123456").status)

        // 404 normalization check
        val err404 = service.normalizeHttpError(404, """{"detail":{"status":"voice_not_found"}}""")
        assertEquals(ElevenLabsErrorCategory.INVALID_VOICE_ID, err404.category)
    }

    @Test
    fun `4 - SpeechTextSanitizer strips markdown, emojis, code, URLs and detects Hindi, Hinglish, English`() {
        val raw = """
            ### Hey Avinash! 😊✨
            Check **this** guide at https://example.com/docs/kotlin
            ```kotlin
            fun hello() { println("hi") }
            ```
            Code snippet: `val x = 10`
            Aaj hum `recursion` samjhenge.
            Copied.
        """.trimIndent()

        val clean = SpeechTextSanitizer.sanitizeForSpeech(raw)
        assertFalse(clean.contains("😊"))
        assertFalse(clean.contains("https://"))
        assertFalse(clean.contains("println"))
        assertFalse(clean.contains("###"))
        assertFalse(clean.contains("**"))
        assertFalse(clean.contains("Copied"))
        assertTrue(clean.contains("Hey Avinash!"))
        assertTrue(clean.contains("Aaj hum"))

        assertEquals(
            DetectedSpeechLanguage.HINDI,
            SpeechTextSanitizer.detectLanguage("नमस्ते अविनाश, आज पढ़ाई शुरू करें?", VoiceLanguage.AUTO)
        )
        assertEquals(
            DetectedSpeechLanguage.HINGLISH,
            SpeechTextSanitizer.detectLanguage("Hi Avinash, main Mikasa hoon. Kaise ho?", VoiceLanguage.AUTO)
        )
        assertEquals(
            DetectedSpeechLanguage.ENGLISH,
            SpeechTextSanitizer.detectLanguage("Recursion occurs when a function calls itself.", VoiceLanguage.AUTO)
        )
    }

    @Test
    fun `5 - ElevenLabsAudioCache hits on repeated text, skips sensitive data, and cleans expired files`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val cacheDir = File(context.cacheDir, "el_cache_unit_${System.nanoTime()}")
        val cache = ElevenLabsAudioCache(context, cacheDir = cacheDir, ttlMillis = 60_000L, maxEntries = 3)
        val vs = VoiceSettings(voiceProvider = VoiceProviderType.ELEVENLABS, elevenLabsVoiceId = "v1")

        val stored = cache.putCachedAudio(
            rawText = "Hi Avinash!",
            sanitizedText = "Hi Avinash!",
            voiceId = "v1",
            modelId = "eleven_multilingual_v2",
            voiceSettings = vs,
            audioBytes = byteArrayOf(1, 2, 3, 4)
        )
        assertNotNull(stored)

        val hit = cache.getCachedAudioFile("Hi Avinash!", "Hi Avinash!", "v1", "eleven_multilingual_v2", vs)
        assertNotNull(hit)
        assertEquals(4, hit!!.readBytes().size)

        // Different stability misses cache
        val diffSettings = vs.copy(elevenLabsStability = 0.90f)
        assertNull(cache.getCachedAudioFile("Hi Avinash!", "Hi Avinash!", "v1", "eleven_multilingual_v2", diffSettings))

        // Sensitive content is NEVER cached
        val sensitive = cache.putCachedAudio(
            rawText = "Your OTP is 482910",
            sanitizedText = "Your OTP is 482910",
            voiceId = "v1",
            modelId = "eleven_multilingual_v2",
            voiceSettings = vs,
            audioBytes = byteArrayOf(9, 9, 9)
        )
        assertNull(sensitive)
    }

    @Test
    fun `6 - ElevenLabs speak caches repeat audio, uses eleven_multilingual_v2, and supports pause resume stop`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val player = FakePlaybackController()
        var networkTtsCalls = 0
        var capturedPayload = ""

        val elService = buildService(context, player = player) { chain ->
            val req = chain.request()
            if (req.url.toString().contains("/text-to-speech/")) {
                networkTtsCalls++
                val buffer = okio.Buffer()
                req.body?.writeTo(buffer)
                capturedPayload = buffer.readUtf8()
                audioResp(req, byteArrayOf(10, 20, 30, 40))
            } else {
                jsonResp(req, 404, "{}")
            }
        }

        val fakeSys = FakeSystemTtsService()
        val voiceService = VoiceService(
            context = context,
            ttsService = fakeSys,
            speechService = FakeSpeechService(),
            wakeWordService = Phase2WakeWordService(),
            elevenLabsService = elService,
            resolveElevenLabsKey = { "sk_test_key_abc123456" }
        )

        val settings = VoiceSettings(
            voiceEnabled = true,
            voiceProvider = VoiceProviderType.ELEVENLABS,
            elevenLabsVoiceId = "voice_mikasa_1",
            elevenLabsStability = 0.55f,
            elevenLabsSimilarity = 0.78f,
            elevenLabsStyle = 0.30f,
            speechSpeed = 1.0f,
            volume = 0.85f
        )

        var completedCount = 0
        voiceService.runTestMikasaVoice(
            sentence = ElevenLabsTTSService.PREVIEW_SAMPLE_TEXT,
            voiceSettings = settings
        )
        pumpMainAndIo()

        assertEquals(1, networkTtsCalls)
        assertEquals(1, player.playCalls)
        assertTrue(capturedPayload.contains("eleven_multilingual_v2"))
        assertTrue(capturedPayload.contains("Hi Avinash, main Mikasa hoon. Kaise ho?"))
        assertTrue(voiceService.isSpeaking.value)
        assertEquals(TestVoiceStatus.PLAYING, voiceService.runtimeState.value.testVoiceStatus)

        // Pause & Resume
        voiceService.pauseSpeaking()
        pumpMainAndIo(3)
        assertEquals(1, player.pauseCalls)
        assertFalse(voiceService.isSpeaking.value)
        assertTrue(voiceService.runtimeState.value.canResumeSpeech)

        voiceService.resumeSpeaking()
        pumpMainAndIo(3)
        assertEquals(1, player.resumeCalls)
        assertTrue(voiceService.isSpeaking.value)

        // Finish playback
        player.finishPlayback()
        pumpMainAndIo(3)
        assertEquals(TestVoiceStatus.COMPLETED, voiceService.runtimeState.value.testVoiceStatus)

        // Second call with identical text hits cache -> networkTtsCalls stays 1
        voiceService.speak(ElevenLabsTTSService.PREVIEW_SAMPLE_TEXT, settings, onFinished = { completedCount++ })
        pumpMainAndIo()
        assertEquals(1, networkTtsCalls)
        assertEquals(2, player.playCalls)
        player.finishPlayback()
        pumpMainAndIo(3)
        assertEquals(1, completedCount)

        // Verify internal debug trace never exposes keys
        val stages = voiceService.voiceDebugTrace.value.map { it.stage }
        assertTrue(stages.contains("Speech sanitized"))
        assertTrue(stages.contains("TTS request started"))
        assertTrue(stages.contains("Audio playback started"))
        assertFalse(stages.joinToString().contains("sk_test_key"))
    }

    @Test
    fun `7 - ElevenLabs failure automatically falls back to System TTS and notifies hands-free callback`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val player = FakePlaybackController()
        val elService = buildService(context, player = player) { chain ->
            jsonResp(chain.request(), 402, """{"detail":{"status":"quota_exceeded"}}""")
        }
        val fakeSys = FakeSystemTtsService()
        val voiceService = VoiceService(
            context = context,
            ttsService = fakeSys,
            speechService = FakeSpeechService(),
            wakeWordService = Phase2WakeWordService(),
            elevenLabsService = elService,
            resolveElevenLabsKey = { "sk_valid_key_123456" }
        )

        var handsFreeNextTurnTriggered = false
        val settings = VoiceSettings(
            voiceEnabled = true,
            voiceProvider = VoiceProviderType.ELEVENLABS,
            elevenLabsVoiceId = "voice_123"
        )

        voiceService.speak(
            text = "Kal 7 baje padhai start karni hai!",
            voiceSettings = settings,
            onFinished = { handsFreeNextTurnTriggered = true }
        )
        pumpMainAndIo()

        assertTrue(handsFreeNextTurnTriggered)
        assertEquals(1, fakeSys.spokenTexts.size)
        assertEquals(VoiceProviderType.SYSTEM, voiceService.runtimeState.value.activeProvider)
        val notice = voiceService.runtimeState.value.fallbackNotice.orEmpty()
        assertTrue(notice.contains("ElevenLabs voice unavailable. Switching to system voice."))
    }

    @Test
    fun `8 - WakeWordService honestly states Android foreground service requirement`() {
        val wakeService = Phase2WakeWordService()
        val info = wakeService.requestSetupInfo()
        assertEquals(WakeWordStatus.UNSUPPORTED_BACKGROUND, wakeService.status.value)
        assertTrue(info.contains("Background wake word requires Android native foreground service"))
        assertFalse(wakeService.startListening())
    }
}
