package com.example.managers

import com.example.services.CommandRouter
import com.example.types.CommandExecutionResult
import com.example.types.CommandIntent

/**
 * Connects voice commands (on-device SpeechRecognizer & Gemini Live transcripts)
 * directly to Mikasa's CommandRouter and SmartphoneControlManager.
 */
class VoiceCommandRouter(
    private val commandRouter: CommandRouter
) {
    private val aiConversationIntents = setOf(
        CommandIntent.GENERAL_CHAT,
        CommandIntent.STUDY_HELP,
        CommandIntent.CODING_HELP,
        CommandIntent.SEARCH_WEB,
        CommandIntent.GENERATE_IMAGE
    )

    suspend fun routeVoiceCommand(transcript: String): CommandExecutionResult {
        return commandRouter.routeAndExecute(transcript)
    }

    /**
     * Used by Gemini Live sessions: checks if a spoken user transcript maps to a real Android
     * smartphone action (open app, flashlight, brightness, volume, scroll, battery, storage, etc.)
     * and executes it natively without disrupting normal conversational turns.
     */
    suspend fun executeIfActionableSmartphoneCommand(transcript: String): CommandExecutionResult? {
        val clean = transcript.trim()
        if (clean.isBlank()) return null
        val parsed = commandRouter.route(clean)
        if (parsed is CommandExecutionResult.HandledByAI && parsed.intent in aiConversationIntents) {
            return null
        }
        val executed = commandRouter.routeAndExecute(clean)
        return when (executed) {
            is CommandExecutionResult.HandledByAI -> null
            else -> executed
        }
    }
}
