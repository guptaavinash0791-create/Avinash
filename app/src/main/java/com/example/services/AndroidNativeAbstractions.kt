package com.example.services

import com.example.types.CommandExecutionResult
import com.example.types.ParsedCommand

/**
 * Future Android Native Integration Abstractions (Phase 3+).
 * Declared as clean interfaces so Android native modules can implement them
 * without breaking Phase 1/2 chat, voice, or Gemini layers.
 */
interface AndroidVoiceService : TextToSpeechService

interface NativeWakeWordService : WakeWordService

interface ForegroundServiceController {
    val isRunning: Boolean
    fun startAssistantService()
    fun stopAssistantService()
}

interface MicrophoneService {
    fun hasRecordPermission(): Boolean
    fun releaseAudioFocus()
}

interface AndroidAccessibilityService {
    val isServiceEnabled: Boolean
    suspend fun performScreenAction(actionDescription: String): Boolean
}

interface AndroidCommandExecutor {
    suspend fun executeNativeCommand(command: ParsedCommand): CommandExecutionResult
}

interface AndroidNotificationService {
    val hasListenerAccess: Boolean
    suspend fun readRecentSummary(): List<String>
}

interface AndroidMediaController {
    suspend fun playMusic(query: String?): Boolean
    suspend fun nextTrack(): Boolean
    suspend fun previousTrack(): Boolean
}
