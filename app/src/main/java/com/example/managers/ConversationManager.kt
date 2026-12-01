package com.example.managers

import com.example.services.ConversationService
import com.example.types.AssistantStatus
import com.example.types.Message
import kotlinx.coroutines.flow.StateFlow

/**
 * Single-responsibility manager wrapping ConversationService for clean turn dispatch,
 * context history access, and streaming controls.
 */
class ConversationManager(
    private val conversationService: ConversationService
) {
    val messages: StateFlow<List<Message>> = conversationService.messages
    val isStreaming: StateFlow<Boolean> = conversationService.isStreaming
    val status: StateFlow<AssistantStatus> = conversationService.status

    fun send(
        text: String,
        forceSpeak: Boolean = false,
        onVoiceTurnComplete: (() -> Unit)? = null
    ) {
        conversationService.sendMessage(
            rawText = text,
            forceSpeakResponse = forceSpeak,
            onVoiceTurnComplete = onVoiceTurnComplete
        )
    }

    fun stopGeneration() = conversationService.stopGeneration()
    fun interruptForUserSpeech() = conversationService.interruptForUserSpeech()
    fun regenerate() = conversationService.regenerateLastResponse()
    fun clear() = conversationService.clearConversation()
}
