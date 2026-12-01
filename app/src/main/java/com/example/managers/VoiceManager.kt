package com.example.managers

import com.example.services.VoiceService
import com.example.types.MikasaVoiceProfile
import com.example.types.VoiceLanguage
import com.example.types.VoiceRuntimeState
import com.example.types.VoiceSettings
import com.example.types.WakeMicState
import kotlinx.coroutines.flow.StateFlow

/**
 * Coordinates WakeWordManager, SpeechRecognitionManager, and TTSManager into the unified
 * "Hey Mikasa" -> acknowledgement ("Haan <user>, bolo.") -> command listening -> speaking -> standby loop.
 */
class VoiceManager(
    private val voiceService: VoiceService,
    val wakeWordManager: WakeWordManager = WakeWordManager(voiceService.wakeWordService),
    val ttsManager: TTSManager = TTSManager(voiceService.ttsService),
    val speechRecognitionManager: SpeechRecognitionManager = SpeechRecognitionManager(voiceService.speechService)
) {
    val runtimeState: StateFlow<VoiceRuntimeState> = voiceService.runtimeState
    val isSpeaking: StateFlow<Boolean> = voiceService.isSpeaking

    fun buildWakeAcknowledgement(preferredUserName: String): String {
        val cleanName = preferredUserName.trim().ifBlank { "Avinash" }
        return "Haan $cleanName, bolo."
    }

    fun speakWakeAcknowledgement(
        preferredUserName: String,
        voiceSettings: VoiceSettings,
        onReadyForCommand: () -> Unit
    ) {
        wakeWordManager.reportMicState(WakeMicState.WAKE_WORD_DETECTED)
        if (!voiceSettings.voiceEnabled) {
            onReadyForCommand()
            return
        }
        val ack = buildWakeAcknowledgement(preferredUserName)
        wakeWordManager.reportMicState(WakeMicState.SPEAKING)
        voiceService.speak(
            text = ack,
            voiceSettings = voiceSettings,
            onFinished = {
                wakeWordManager.reportMicState(WakeMicState.COMMAND_LISTENING)
                onReadyForCommand()
            }
        )
    }

    fun startCommandListening(
        language: VoiceLanguage,
        onTranscript: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        wakeWordManager.reportMicState(WakeMicState.COMMAND_LISTENING)
        voiceService.startListening(
            language = language,
            onTranscript = onTranscript,
            onError = { msg ->
                wakeWordManager.resumeAfterCommand()
                onError(msg)
            }
        )
    }

    fun previewProfile(profile: MikasaVoiceProfile, settings: VoiceSettings) {
        voiceService.previewVoiceProfile(profile, settings)
    }

    fun interruptCurrentTurn(): Boolean = voiceService.interruptCurrentTurn()

    fun stopAllVoiceActivity() {
        voiceService.stopSpeaking()
        voiceService.cancelListening()
    }
}
