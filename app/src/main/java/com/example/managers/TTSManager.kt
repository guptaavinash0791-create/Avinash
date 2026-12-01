package com.example.managers

import com.example.services.TextToSpeechService
import com.example.types.MikasaVoiceProfile
import com.example.types.SystemVoiceProfile
import com.example.types.TtsEngineProfile
import com.example.types.VoiceLanguage
import com.example.utils.LanguageDetector
import kotlinx.coroutines.flow.StateFlow

/**
 * Single-responsibility manager for native Android TTS playback, 5 female voice profiles,
 * queue control, and speed/pitch/volume persistence hooks.
 */
class TTSManager(
    private val ttsService: TextToSpeechService
) {
    val isSpeaking: StateFlow<Boolean> = ttsService.isSpeaking
    val isPaused: StateFlow<Boolean> = ttsService.isPaused
    val isAvailable: StateFlow<Boolean> = ttsService.isAvailable
    val availableVoices: StateFlow<List<SystemVoiceProfile>> = ttsService.availableVoices
    val availableEngines: StateFlow<List<TtsEngineProfile>> = ttsService.availableEngines

    fun speak(
        text: String,
        profile: MikasaVoiceProfile,
        language: VoiceLanguage,
        preferredLanguageTag: String,
        rate: Float,
        pitch: Float,
        volume: Float,
        voiceId: String,
        normalize: Boolean,
        onFinished: (() -> Unit)? = null
    ) {
        val effectiveLocale = LanguageDetector.resolveEffectiveLocaleTag(language, preferredLanguageTag)
        ttsService.setVoiceProfile(profile)
        ttsService.setLanguage(language)
        ttsService.setLocaleTag(effectiveLocale)
        ttsService.setPronunciationNormalization(normalize)
        ttsService.setRate(rate)
        ttsService.setPitch(pitch)
        ttsService.setVolume(volume)
        ttsService.setVoice(voiceId)
        ttsService.speak(text, onFinished)
    }

    fun stop() = ttsService.stop()
    fun pause() = ttsService.pause()
    fun resume() = ttsService.resume()
    fun setEngine(packageName: String) = ttsService.setEngine(packageName)
    fun release() = ttsService.release()
}
