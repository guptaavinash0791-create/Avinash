package com.example.managers

import com.example.services.DefaultPhraseWakeWordEngine
import com.example.services.WakeWordEngine
import com.example.services.WakeWordService
import com.example.services.WakeWordStateMachine
import com.example.types.WakeMicState
import com.example.types.WakeWordSensitivityLevel
import com.example.types.WakeWordStatus
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Single-responsibility manager coordinating wake-word detection, bounded state transitions,
 * and trailing command extraction after "Hey Mikasa".
 */
class WakeWordManager(
    private val wakeWordService: WakeWordService,
    private val engine: WakeWordEngine = DefaultPhraseWakeWordEngine(),
    val stateMachine: WakeWordStateMachine = WakeWordStateMachine()
) {
    val status: StateFlow<WakeWordStatus> = wakeWordService.status
    val micState: StateFlow<WakeMicState> = wakeWordService.micState
    val isListeningActive: StateFlow<Boolean> = wakeWordService.isListeningActive
    val wakeTriggers: SharedFlow<String> = wakeWordService.wakeTriggers

    fun start(wakePhrase: String, sensitivityScore: Float): Boolean {
        wakeWordService.setWakePhrase(wakePhrase)
        wakeWordService.setSensitivityScore(sensitivityScore)
        val ok = wakeWordService.startListening()
        if (ok) stateMachine.startWakeListening() else stateMachine.stop()
        return ok
    }

    fun stop() {
        wakeWordService.stopListening()
        stateMachine.stop()
    }

    fun pauseForCommand() {
        wakeWordService.pauseForCommandTurn()
        stateMachine.beginCommandListening()
    }

    fun resumeAfterCommand() {
        wakeWordService.resumeAfterCommandTurn()
        stateMachine.resumeWakeListening()
    }

    fun reportMicState(state: WakeMicState) {
        wakeWordService.reportMicState(state)
        when (state) {
            WakeMicState.IDLE -> stateMachine.stop()
            WakeMicState.WAKE_WORD_LISTENING -> stateMachine.resumeWakeListening()
            WakeMicState.WAKE_WORD_DETECTED -> stateMachine.onWakePhraseDetected()
            WakeMicState.COMMAND_LISTENING -> stateMachine.beginCommandListening()
            WakeMicState.PROCESSING -> stateMachine.beginProcessing()
            WakeMicState.SPEAKING -> stateMachine.beginSpeaking()
        }
    }

    fun extractTrailingCommand(transcript: String, wakePhrase: String): String {
        return engine.extractTrailingCommand(transcript, wakePhrase)
    }

    fun matches(transcript: String, wakePhrase: String, sensitivity: WakeWordSensitivityLevel): Boolean {
        return engine.matchesWakePhrase(transcript, wakePhrase, sensitivity)
    }
}
