package com.example.managers

import com.example.services.SpeechRecognitionService
import com.example.types.VoiceLanguage
import kotlinx.coroutines.flow.StateFlow

/**
 * Single-responsibility manager for one-at-a-time SpeechRecognizer sessions so duplicate
 * mic listeners never overlap.
 */
class SpeechRecognitionManager(
    private val speechService: SpeechRecognitionService
) {
    val isListening: StateFlow<Boolean> = speechService.isListening
    val partialTranscript: StateFlow<String> = speechService.partialTranscript
    val rmsAmplitude: StateFlow<Float> = speechService.rmsAmplitude

    fun isAvailable(): Boolean = speechService.isAvailable()

    fun startSingleSession(
        language: VoiceLanguage,
        preferredLocaleTag: String,
        onResult: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        if (isListening.value) {
            speechService.cancel()
        }
        speechService.setPreferredLocaleTag(preferredLocaleTag)
        speechService.startListening(
            language = language,
            onResult = onResult,
            onError = onError
        )
    }

    fun stop() = speechService.stopListening()
    fun cancel() = speechService.cancel()
    fun release() = speechService.release()
}
